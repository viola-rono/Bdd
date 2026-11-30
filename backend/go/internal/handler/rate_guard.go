package handler

import (
	"context"
	"sync"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"telefam.company/backend/internal/cgo"
)

type RateGuard struct {
	Engine *cgo.Engine
	DB     *pgxpool.Pool

	mu          sync.Mutex
	rateBuckets map[string][]int64
}

func NewRateGuard(engine *cgo.Engine, db *pgxpool.Pool) *RateGuard {
	return &RateGuard{
		Engine:      engine,
		DB:          db,
		rateBuckets: make(map[string][]int64),
	}
}

func (g *RateGuard) CheckAndScore(
	ctx context.Context,
	accountID, deviceFP, ipFP, actionType string,
) (allowed bool, blockedByRisk bool) {
	if g == nil || g.Engine == nil {
		return false, true
	}

	accLimit := 20
	devLimit := 25
	ipLimit := 40
	switch actionType {
	case "report":
		accLimit = 5
		devLimit = 8
		ipLimit = 15
	case "media":
		accLimit = 15
		devLimit = 20
		ipLimit = 30
	case "block":
		accLimit = 15
		devLimit = 20
		ipLimit = 30
	case "privacy", "theme", "mute", "disappearing":
		accLimit = 30
		devLimit = 40
		ipLimit = 60
	case "chat_send", "chat_ws":
		accLimit = 90
		devLimit = 120
		ipLimit = 240
	case "chat_key", "fcm":
		accLimit = 40
		devLimit = 60
		ipLimit = 100
	}

	g.mu.Lock()
	if g.rateBuckets == nil {
		g.rateBuckets = make(map[string][]int64)
	}
	nowMs := time.Now().UnixMilli()
	cutoff60s := nowMs - 60_000
	cutoffHour := nowMs - 3_600_000

	prune := func(key string, limit int) (int32, int64, bool) {
		arr := g.rateBuckets[key]
		kept := arr[:0]
		var minInterval int64 = 60_000
		var lastTs int64
		for _, ts := range arr {
			if ts >= cutoffHour {
				kept = append(kept, ts)
				if ts >= cutoff60s && lastTs > 0 && (ts-lastTs) < minInterval {
					minInterval = ts - lastTs
				}
				lastTs = ts
			}
		}
		if lastTs > 0 && (nowMs-lastTs) < minInterval {
			minInterval = nowMs - lastTs
		}
		kept = append(kept, nowMs)
		g.rateBuckets[key] = kept

		var last60 int32
		for _, ts := range kept {
			if ts >= cutoff60s {
				last60++
			}
		}
		return last60, minInterval, int(last60) <= limit
	}

	acc60, minIntMs, accOk := prune("acc:"+actionType+":"+accountID, accLimit)
	_, _, devOk := prune("dev:"+actionType+":"+deviceFP, devLimit)
	_, _, ipOk := prune("ip:"+actionType+":"+ipFP, ipLimit)
	accHour := int32(len(g.rateBuckets["acc:"+actionType+":"+accountID]))
	g.mu.Unlock()

	var riskScore int32
	if actionType == "chat_send" {
		riskScore = g.Engine.EvaluateChatRisk(acc60/2, acc60, 1, minIntMs)
	} else {
		riskScore = g.Engine.EvaluateFollowRisk(acc60, accHour, minIntMs, 100)
	}
	blocked := riskScore >= 80 || !accOk || !devOk || !ipOk

	if g.DB != nil {
		tx, err := g.DB.BeginTx(ctx, pgx.TxOptions{})
		if err == nil {
			_, _ = tx.Exec(ctx, "SET LOCAL ROLE telefam_auth_worker")
			_, _ = tx.Exec(ctx, `
				INSERT INTO telefam_follow_risk_events (account_id, device_fingerprint, ip_fingerprint, action_type, risk_score, blocked)
				VALUES ($1::uuid, $2, $3, $4, $5, $6)
			`, accountID, deviceFP, ipFP, actionType, riskScore, blocked)
			_ = tx.Commit(ctx)
		}
	}
	return accOk && devOk && ipOk, riskScore >= 80
}
