-module(telefam_rate_limiter).
-behaviour(gen_server).

-export([start_link/0, check_and_record/3, check_follow_action/3, cooldown_for_count/1]).
-export([init/1, handle_call/3, handle_cast/2, handle_info/2, terminate/2]).

-define(TABLE_ACC, telefam_acc_cooldowns).
-define(TABLE_DEV, telefam_dev_buckets).
-define(TABLE_IP,  telefam_ip_buckets).
-define(PRUNE_INTERVAL_MS, 60000).

start_link() ->
    gen_server:start_link({local, ?MODULE}, ?MODULE, [], []).

%% Exact OTP resend cooldown schedule:
%% 1m (60s) x3 -> 15m (900s) -> 1h (3600s) -> 1d (86400s)
cooldown_for_count(Count) when Count =< 3 -> 60;
cooldown_for_count(4) -> 900;
cooldown_for_count(5) -> 3600;
cooldown_for_count(_) -> 86400.

check_and_record(AccountKey, DeviceFp, IpFp) ->
    gen_server:call(?MODULE, {check_and_record, AccountKey, DeviceFp, IpFp}).

check_follow_action(AccountKey, DeviceFp, IpFp) ->
    gen_server:call(?MODULE, {check_follow_action, AccountKey, DeviceFp, IpFp}).

init([]) ->
    ets:new(?TABLE_ACC, [named_table, set, private]),
    ets:new(?TABLE_DEV, [named_table, set, private]),
    ets:new(?TABLE_IP,  [named_table, set, private]),
    erlang:send_after(?PRUNE_INTERVAL_MS, self(), prune_expired),
    {ok, #{}}.

handle_call({check_and_record, AccountKey, DeviceFp, IpFp}, _From, State) ->
    Now = erlang:system_time(second),
    case check_bucket(?TABLE_IP, IpFp, Now, 900, 15) of
        {deny, RetryIp} ->
            {reply, {deny, RetryIp, RetryIp, 0}, State};
        allow ->
            case check_bucket(?TABLE_DEV, DeviceFp, Now, 900, 8) of
                {deny, RetryDev} ->
                    {reply, {deny, RetryDev, RetryDev, 0}, State};
                allow ->
                    Reply = advance_account_cooldown(AccountKey, Now),
                    {reply, Reply, State}
            end
    end;
handle_call({check_follow_action, AccountKey, DeviceFp, IpFp}, _From, State) ->
    Now = erlang:system_time(second),
    case check_bucket(?TABLE_IP, <<"flw:", IpFp/binary>>, Now, 60, 40) of
        {deny, RetryIp} ->
            {reply, {deny, RetryIp}, State};
        allow ->
            case check_bucket(?TABLE_DEV, <<"flw:", DeviceFp/binary>>, Now, 60, 25) of
                {deny, RetryDev} ->
                    {reply, {deny, RetryDev}, State};
                allow ->
                    case check_bucket(?TABLE_ACC, <<"flw:", AccountKey/binary>>, Now, 60, 20) of
                        {deny, RetryAcc} -> {reply, {deny, RetryAcc}, State};
                        allow -> {reply, allow, State}
                    end
            end
    end;
handle_call(_Req, _From, State) ->
    {reply, {error, unknown_call}, State}.

handle_cast(_Msg, State) ->
    {noreply, State}.

handle_info(prune_expired, State) ->
    Now = erlang:system_time(second),
    prune_table(?TABLE_ACC, Now),
    prune_table(?TABLE_DEV, Now),
    prune_table(?TABLE_IP, Now),
    erlang:send_after(?PRUNE_INTERVAL_MS, self(), prune_expired),
    {noreply, State};
handle_info(_Info, State) ->
    {noreply, State}.

terminate(_Reason, _State) ->
    ok.

check_bucket(_Table, <<>>, _Now, _WindowSec, _MaxHits) ->
    allow;
check_bucket(Table, Key, Now, WindowSec, MaxHits) ->
    case ets:lookup(Table, Key) of
        [{Key, Hits, WindowStart}] when (Now - WindowStart) < WindowSec ->
            if
                Hits >= MaxHits ->
                    {deny, max(1, (WindowStart + WindowSec) - Now)};
                true ->
                    ets:insert(Table, {Key, Hits + 1, WindowStart}),
                    allow
            end;
        _ ->
            ets:insert(Table, {Key, 1, Now}),
            allow
    end.

advance_account_cooldown(AccountKey, Now) ->
    {Count, NextAllowed, WindowReset} =
        case ets:lookup(?TABLE_ACC, AccountKey) of
            [{AccountKey, C, NA, WR}] when Now < WR -> {C, NA, WR};
            _ -> {0, 0, Now + 86400}
        end,
    if
        NextAllowed > Now ->
            {deny, NextAllowed - Now, cooldown_for_count(Count), Count};
        true ->
            NewCount = Count + 1,
            Cooldown = cooldown_for_count(NewCount),
            ets:insert(?TABLE_ACC, {AccountKey, NewCount, Now + Cooldown, Now + 86400}),
            {allow, 0, Cooldown, NewCount}
    end.

prune_table(Table, Now) ->
    ets:foldl(fun(Entry, Acc) ->
        case Entry of
            {Key, _C, _NA, WR} when Now >= WR -> ets:delete(Table, Key);
            {Key, _Hits, WS} when (Now - WS) >= 3600 -> ets:delete(Table, Key);
            _ -> ok
        end,
        Acc
    end, ok, Table).
