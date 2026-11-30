package com.telefam.company.app.security

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale
import java.util.TimeZone

data class CountryPhoneSpec(
    val isoCode: String,
    val name: String,
    val dialCode: String,
    val bandColors: List<Long>,
    val minDigits: Int,
    val maxDigits: Int,
    val nationalRegex: Regex
)

object TelefamCountryDirectory {

    val countries: List<CountryPhoneSpec> = listOf(
        CountryPhoneSpec("KE", "Kenya", "+254", listOf(0xFF111111L, 0xFFBB0000L, 0xFF006600L), 9, 9, Regex("^[17][0-9]{8}$")),
        CountryPhoneSpec("US", "United States", "+1", listOf(0xFF3C3B6EL, 0xFFB22234L, 0xFFFFFFFFL), 10, 10, Regex("^[2-9][0-9]{9}$")),
        CountryPhoneSpec("GB", "United Kingdom", "+44", listOf(0xFF012169L, 0xFFFFFFFFL, 0xFFC8102EL), 10, 10, Regex("^[1-9][0-9]{9}$")),
        CountryPhoneSpec("CA", "Canada", "+1", listOf(0xFFD80621L, 0xFFFFFFFFL, 0xFFD80621L), 10, 10, Regex("^[2-9][0-9]{9}$")),
        CountryPhoneSpec("NG", "Nigeria", "+234", listOf(0xFF008751L, 0xFFFFFFFFL, 0xFF008751L), 10, 10, Regex("^[789][01][0-9]{8}$")),
        CountryPhoneSpec("UG", "Uganda", "+256", listOf(0xFF111111L, 0xFFFCDC04L, 0xFFD90000L), 9, 9, Regex("^[347][0-9]{8}$")),
        CountryPhoneSpec("TZ", "Tanzania", "+255", listOf(0xFF1EB53AL, 0xFFFCD116L, 0xFF00A3DDL), 9, 9, Regex("^[67][0-9]{8}$")),
        CountryPhoneSpec("ZA", "South Africa", "+27", listOf(0xFFE03C31L, 0xFF007749L, 0xFF001489L), 9, 9, Regex("^[1-8][0-9]{8}$")),
        CountryPhoneSpec("GH", "Ghana", "+233", listOf(0xFFCF0921L, 0xFFFCD116L, 0xFF006B3FL), 9, 9, Regex("^[235][0-9]{8}$")),
        CountryPhoneSpec("IN", "India", "+91", listOf(0xFFFF9933L, 0xFFFFFFFFL, 0xFF138808L), 10, 10, Regex("^[6-9][0-9]{9}$")),
        CountryPhoneSpec("DE", "Germany", "+49", listOf(0xFF111111L, 0xFFDD0000L, 0xFFFFCE00L), 10, 11, Regex("^1[5-7][0-9]{8,9}$|^[2-9][0-9]{8,10}$")),
        CountryPhoneSpec("FR", "France", "+33", listOf(0xFF0055A4L, 0xFFFFFFFFL, 0xFFEF4135L), 9, 9, Regex("^[1-9][0-9]{8}$")),
        CountryPhoneSpec("AE", "United Arab Emirates", "+971", listOf(0xFF00732FL, 0xFFFFFFFFL, 0xFF111111L), 9, 9, Regex("^5[0-9]{8}$|^[2-4679][0-9]{7}$")),
        CountryPhoneSpec("AU", "Australia", "+61", listOf(0xFF00008BL, 0xFFFFFFFFL, 0xFFFF0000L), 9, 9, Regex("^[2-478][0-9]{8}$")),
        CountryPhoneSpec("BR", "Brazil", "+55", listOf(0xFF009C3BL, 0xFFFFDF00L, 0xFF002776L), 10, 11, Regex("^[1-9]{2}9?[0-9]{8}$")),
        CountryPhoneSpec("JP", "Japan", "+81", listOf(0xFFFFFFFFL, 0xFFBC002DL, 0xFFFFFFFFL), 10, 10, Regex("^[1-9][0-9]{9}$"))
    )

    private val timezoneToIso: Map<String, String> = mapOf(
        "Africa/Nairobi" to "KE",
        "Africa/Kampala" to "UG",
        "Africa/Dar_es_Salaam" to "TZ",
        "Africa/Lagos" to "NG",
        "Africa/Johannesburg" to "ZA",
        "Africa/Accra" to "GH",
        "Europe/London" to "GB",
        "Europe/Berlin" to "DE",
        "Europe/Paris" to "FR",
        "Asia/Kolkata" to "IN",
        "Asia/Calcutta" to "IN",
        "Asia/Dubai" to "AE",
        "Asia/Tokyo" to "JP",
        "Australia/Sydney" to "AU",
        "Australia/Melbourne" to "AU",
        "America/Sao_Paulo" to "BR",
        "America/Toronto" to "CA",
        "America/Vancouver" to "CA",
        "America/New_York" to "US",
        "America/Chicago" to "US",
        "America/Denver" to "US",
        "America/Los_Angeles" to "US"
    )

    fun detectSuggestedCountry(context: Context): CountryPhoneSpec {
        val tm = runCatching {
            context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        }.getOrNull()

        val carrierIso = sequenceOf(
            tm?.networkCountryIso,
            tm?.simCountryIso
        )
            .mapNotNull { it?.trim()?.uppercase(Locale.US) }
            .firstOrNull { iso -> iso.length == 2 && countries.any { it.isoCode == iso } }

        if (carrierIso != null) {
            return countries.first { it.isoCode == carrierIso }
        }

        val tzIso = timezoneToIso[TimeZone.getDefault().id]
        if (tzIso != null) {
            countries.firstOrNull { it.isoCode == tzIso }?.let { return it }
        }

        val localeIso = Locale.getDefault().country.uppercase(Locale.US)
        return countries.firstOrNull { it.isoCode == localeIso } ?: countries.first()
    }

    fun normalizeNationalDigits(raw: String): String {
        val digitsOnly = raw.filter { it.isDigit() }
        return if (digitsOnly.startsWith("0") && digitsOnly.length > 1) {
            digitsOnly.dropWhile { it == '0' }
        } else {
            digitsOnly
        }
    }

    fun isValidPhoneForCountry(rawInput: String, spec: CountryPhoneSpec): Boolean {
        val national = normalizeNationalDigits(rawInput)
        if (national.length !in spec.minDigits..spec.maxDigits) return false
        return spec.nationalRegex.matches(national)
    }
}
