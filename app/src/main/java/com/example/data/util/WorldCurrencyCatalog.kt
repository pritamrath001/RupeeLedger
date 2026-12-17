package com.example.data.util

import java.util.Locale

data class WorldCurrencyOption(
    val countryName: String,
    val countryCode: String,
    val currencyCode: String,
    val currencyName: String,
    val symbol: String,
    val useIndianGrouping: Boolean = false,
    val zeroDecimal: Boolean = false,
    val aliases: String = ""
) {
    val flag: String
        get() {
            if (countryCode.length != 2) return "🌍"
            val first = Character.toChars(0x1F1E6 + (countryCode[0].uppercaseChar() - 'A'))
            val second = Character.toChars(0x1F1E6 + (countryCode[1].uppercaseChar() - 'A'))
            return String(first) + String(second)
        }

    /** Stored in AppPreferences.mainCurrency / subCurrency (e.g. "INR (₹)", "USD ($)") */
    val settingValue: String
        get() = "$currencyCode ($symbol)"

    fun matchesQuery(queryLower: String): Boolean {
        if (queryLower.isBlank()) return true
        return countryName.lowercase(Locale.ROOT).contains(queryLower) ||
            currencyName.lowercase(Locale.ROOT).contains(queryLower) ||
            currencyCode.lowercase(Locale.ROOT).contains(queryLower) ||
            symbol.lowercase(Locale.ROOT).contains(queryLower) ||
            countryCode.lowercase(Locale.ROOT) == queryLower ||
            (aliases.isNotEmpty() && aliases.lowercase(Locale.ROOT).contains(queryLower))
    }
}

/**
 * Complete catalog of all ~195 sovereign countries & major territories with their official
 * ISO-4217 currencies, native symbols, flags, and number grouping conventions.
 * India (INR ₹) is pinned first as the default currency.
 */
object WorldCurrencyCatalog {

    val DEFAULT_INR = WorldCurrencyOption(
        countryName = "India",
        countryCode = "IN",
        currencyCode = "INR",
        currencyName = "Indian Rupee",
        symbol = "₹",
        useIndianGrouping = true,
        aliases = "Bharat Hindustan Rupees Rs IND"
    )

    val popularCountryCodes: List<String> = listOf(
        "IN", "US", "AE", "GB", "EU", "SA", "CA", "AU", "SG", "JP", "NP", "BD"
    )

    val allCountries: List<WorldCurrencyOption> = listOf(
        DEFAULT_INR,
        WorldCurrencyOption("Afghanistan", "AF", "AFN", "Afghan Afghani", "؋"),
        WorldCurrencyOption("Albania", "AL", "ALL", "Albanian Lek", "L"),
        WorldCurrencyOption("Algeria", "DZ", "DZD", "Algerian Dinar", "DA"),
        WorldCurrencyOption("Andorra", "AD", "EUR", "Euro", "€"),
        WorldCurrencyOption("Angola", "AO", "AOA", "Angolan Kwanza", "Kz"),
        WorldCurrencyOption("Antigua and Barbuda", "AG", "XCD", "East Caribbean Dollar", "EC$"),
        WorldCurrencyOption("Argentina", "AR", "ARS", "Argentine Peso", "$"),
        WorldCurrencyOption("Armenia", "AM", "AMD", "Armenian Dram", "֏"),
        WorldCurrencyOption("Australia", "AU", "AUD", "Australian Dollar", "A$", aliases = "Aussie"),
        WorldCurrencyOption("Austria", "AT", "EUR", "Euro", "€"),
        WorldCurrencyOption("Azerbaijan", "AZ", "AZN", "Azerbaijani Manat", "₼"),
        WorldCurrencyOption("Bahamas", "BS", "BSD", "Bahamian Dollar", "B$"),
        WorldCurrencyOption("Bahrain", "BH", "BHD", "Bahraini Dinar", "BD"),
        WorldCurrencyOption("Bangladesh", "BD", "BDT", "Bangladeshi Taka", "৳", useIndianGrouping = true, aliases = "Taka Dhaka"),
        WorldCurrencyOption("Barbados", "BB", "BBD", "Barbadian Dollar", "Bds$"),
        WorldCurrencyOption("Belarus", "BY", "BYN", "Belarusian Ruble", "Br"),
        WorldCurrencyOption("Belgium", "BE", "EUR", "Euro", "€"),
        WorldCurrencyOption("Belize", "BZ", "BZD", "Belize Dollar", "BZ$"),
        WorldCurrencyOption("Benin", "BJ", "XOF", "West African CFA Franc", "CFA", zeroDecimal = true),
        WorldCurrencyOption("Bhutan", "BT", "BTN", "Bhutanese Ngultrum", "Nu.", useIndianGrouping = true),
        WorldCurrencyOption("Bolivia", "BO", "BOB", "Bolivian Boliviano", "Bs."),
        WorldCurrencyOption("Bosnia and Herzegovina", "BA", "BAM", "Convertible Mark", "KM"),
        WorldCurrencyOption("Botswana", "BW", "BWP", "Botswana Pula", "P"),
        WorldCurrencyOption("Brazil", "BR", "BRL", "Brazilian Real", "R$"),
        WorldCurrencyOption("Brunei", "BN", "BND", "Brunei Dollar", "B$"),
        WorldCurrencyOption("Bulgaria", "BG", "BGN", "Bulgarian Lev", "лв"),
        WorldCurrencyOption("Burkina Faso", "BF", "XOF", "West African CFA Franc", "CFA", zeroDecimal = true),
        WorldCurrencyOption("Burundi", "BI", "BIF", "Burundian Franc", "FBu", zeroDecimal = true),
        WorldCurrencyOption("Cabo Verde", "CV", "CVE", "Cape Verdean Escudo", "$", aliases = "Cape Verde"),
        WorldCurrencyOption("Cambodia", "KH", "KHR", "Cambodian Riel", "៛"),
        WorldCurrencyOption("Cameroon", "CM", "XAF", "Central African CFA Franc", "FCFA", zeroDecimal = true),
        WorldCurrencyOption("Canada", "CA", "CAD", "Canadian Dollar", "C$"),
        WorldCurrencyOption("Central African Republic", "CF", "XAF", "Central African CFA Franc", "FCFA", zeroDecimal = true),
        WorldCurrencyOption("Chad", "TD", "XAF", "Central African CFA Franc", "FCFA", zeroDecimal = true),
        WorldCurrencyOption("Chile", "CL", "CLP", "Chilean Peso", "$", zeroDecimal = true),
        WorldCurrencyOption("China", "CN", "CNY", "Chinese Yuan Renminbi", "¥", aliases = "RMB Yuan"),
        WorldCurrencyOption("Colombia", "CO", "COP", "Colombian Peso", "$"),
        WorldCurrencyOption("Comoros", "KM", "KMF", "Comorian Franc", "CF", zeroDecimal = true),
        WorldCurrencyOption("Congo (Brazzaville)", "CG", "XAF", "Central African CFA Franc", "FCFA", zeroDecimal = true),
        WorldCurrencyOption("Congo (Kinshasa / DRC)", "CD", "CDF", "Congolese Franc", "FC"),
        WorldCurrencyOption("Costa Rica", "CR", "CRC", "Costa Rican Colón", "₡"),
        WorldCurrencyOption("Croatia", "HR", "EUR", "Euro", "€"),
        WorldCurrencyOption("Cuba", "CU", "CUP", "Cuban Peso", "₱"),
        WorldCurrencyOption("Cyprus", "CY", "EUR", "Euro", "€"),
        WorldCurrencyOption("Czech Republic", "CZ", "CZK", "Czech Koruna", "Kč", aliases = "Czechia"),
        WorldCurrencyOption("Denmark", "DK", "DKK", "Danish Krone", "kr"),
        WorldCurrencyOption("Djibouti", "DJ", "DJF", "Djiboutian Franc", "Fdj", zeroDecimal = true),
        WorldCurrencyOption("Dominica", "DM", "XCD", "East Caribbean Dollar", "EC$"),
        WorldCurrencyOption("Dominican Republic", "DO", "DOP", "Dominican Peso", "RD$"),
        WorldCurrencyOption("Ecuador", "EC", "USD", "US Dollar", "$"),
        WorldCurrencyOption("Egypt", "EG", "EGP", "Egyptian Pound", "E£"),
        WorldCurrencyOption("El Salvador", "SV", "USD", "US Dollar", "$"),
        WorldCurrencyOption("Equatorial Guinea", "GQ", "XAF", "Central African CFA Franc", "FCFA", zeroDecimal = true),
        WorldCurrencyOption("Eritrea", "ER", "ERN", "Eritrean Nakfa", "Nfk"),
        WorldCurrencyOption("Estonia", "EE", "EUR", "Euro", "€"),
        WorldCurrencyOption("Eswatini", "SZ", "SZL", "Swazi Lilangeni", "E", aliases = "Swaziland"),
        WorldCurrencyOption("Ethiopia", "ET", "ETB", "Ethiopian Birr", "Br"),
        WorldCurrencyOption("European Union", "EU", "EUR", "Euro", "€", aliases = "Europe Eurozone"),
        WorldCurrencyOption("Fiji", "FJ", "FJD", "Fijian Dollar", "FJ$"),
        WorldCurrencyOption("Finland", "FI", "EUR", "Euro", "€"),
        WorldCurrencyOption("France", "FR", "EUR", "Euro", "€", aliases = "Paris"),
        WorldCurrencyOption("Gabon", "GA", "XAF", "Central African CFA Franc", "FCFA", zeroDecimal = true),
        WorldCurrencyOption("Gambia", "GM", "GMD", "Gambian Dalasi", "D"),
        WorldCurrencyOption("Georgia", "GE", "GEL", "Georgian Lari", "₾"),
        WorldCurrencyOption("Germany", "DE", "EUR", "Euro", "€", aliases = "Deutschland Berlin"),
        WorldCurrencyOption("Ghana", "GH", "GHS", "Ghanaian Cedi", "₵"),
        WorldCurrencyOption("Greece", "GR", "EUR", "Euro", "€"),
        WorldCurrencyOption("Grenada", "GD", "XCD", "East Caribbean Dollar", "EC$"),
        WorldCurrencyOption("Guatemala", "GT", "GTQ", "Guatemalan Quetzal", "Q"),
        WorldCurrencyOption("Guinea", "GN", "GNF", "Guinean Franc", "FG", zeroDecimal = true),
        WorldCurrencyOption("Guinea-Bissau", "GW", "XOF", "West African CFA Franc", "CFA", zeroDecimal = true),
        WorldCurrencyOption("Guyana", "GY", "GYD", "Guyanese Dollar", "G$"),
        WorldCurrencyOption("Haiti", "HT", "HTG", "Haitian Gourde", "G"),
        WorldCurrencyOption("Honduras", "HN", "HNL", "Honduran Lempira", "L"),
        WorldCurrencyOption("Hong Kong", "HK", "HKD", "Hong Kong Dollar", "HK$"),
        WorldCurrencyOption("Hungary", "HU", "HUF", "Hungarian Forint", "Ft"),
        WorldCurrencyOption("Iceland", "IS", "ISK", "Icelandic Króna", "kr", zeroDecimal = true),
        WorldCurrencyOption("Indonesia", "ID", "IDR", "Indonesian Rupiah", "Rp", zeroDecimal = true, aliases = "Bali Jakarta"),
        WorldCurrencyOption("Iran", "IR", "IRR", "Iranian Rial", "﷼"),
        WorldCurrencyOption("Iraq", "IQ", "IQD", "Iraqi Dinar", "ع.د"),
        WorldCurrencyOption("Ireland", "IE", "EUR", "Euro", "€"),
        WorldCurrencyOption("Israel", "IL", "ILS", "Israeli New Shekel", "₪"),
        WorldCurrencyOption("Italy", "IT", "EUR", "Euro", "€", aliases = "Rome"),
        WorldCurrencyOption("Ivory Coast (Côte d'Ivoire)", "CI", "XOF", "West African CFA Franc", "CFA", zeroDecimal = true),
        WorldCurrencyOption("Jamaica", "JM", "JMD", "Jamaican Dollar", "J$"),
        WorldCurrencyOption("Japan", "JP", "JPY", "Japanese Yen", "¥", zeroDecimal = true, aliases = "Tokyo Yen"),
        WorldCurrencyOption("Jordan", "JO", "JOD", "Jordanian Dinar", "JD"),
        WorldCurrencyOption("Kazakhstan", "KZ", "KZT", "Kazakhstani Tenge", "₸"),
        WorldCurrencyOption("Kenya", "KE", "KES", "Kenyan Shilling", "KSh"),
        WorldCurrencyOption("Kiribati", "KI", "AUD", "Australian Dollar", "A$"),
        WorldCurrencyOption("Kosovo", "XK", "EUR", "Euro", "€"),
        WorldCurrencyOption("Kuwait", "KW", "KWD", "Kuwaiti Dinar", "KD", aliases = "Dinar"),
        WorldCurrencyOption("Kyrgyzstan", "KG", "KGS", "Kyrgyzstani Som", "с"),
        WorldCurrencyOption("Laos", "LA", "LAK", "Lao Kip", "₭"),
        WorldCurrencyOption("Latvia", "LV", "EUR", "Euro", "€"),
        WorldCurrencyOption("Lebanon", "LB", "LBP", "Lebanese Pound", "L£"),
        WorldCurrencyOption("Lesotho", "LS", "LSL", "Lesotho Loti", "L"),
        WorldCurrencyOption("Liberia", "LR", "LRD", "Liberian Dollar", "L$"),
        WorldCurrencyOption("Libya", "LY", "LYD", "Libyan Dinar", "LD"),
        WorldCurrencyOption("Liechtenstein", "LI", "CHF", "Swiss Franc", "CHF"),
        WorldCurrencyOption("Lithuania", "LT", "EUR", "Euro", "€"),
        WorldCurrencyOption("Luxembourg", "LU", "EUR", "Euro", "€"),
        WorldCurrencyOption("Macau", "MO", "MOP", "Macanese Pataca", "MOP$"),
        WorldCurrencyOption("Madagascar", "MG", "MGA", "Malagasy Ariary", "Ar"),
        WorldCurrencyOption("Malawi", "MW", "MWK", "Malawian Kwacha", "MK"),
        WorldCurrencyOption("Malaysia", "MY", "MYR", "Malaysian Ringgit", "RM", aliases = "Kuala Lumpur"),
        WorldCurrencyOption("Maldives", "MV", "MVR", "Maldivian Rufiyaa", "Rf"),
        WorldCurrencyOption("Mali", "ML", "XOF", "West African CFA Franc", "CFA", zeroDecimal = true),
        WorldCurrencyOption("Malta", "MT", "EUR", "Euro", "€"),
        WorldCurrencyOption("Marshall Islands", "MH", "USD", "US Dollar", "$"),
        WorldCurrencyOption("Mauritania", "MR", "MRU", "Mauritanian Ouguiya", "UM"),
        WorldCurrencyOption("Mauritius", "MU", "MUR", "Mauritian Rupee", "₨"),
        WorldCurrencyOption("Mexico", "MX", "MXN", "Mexican Peso", "Mex$"),
        WorldCurrencyOption("Micronesia", "FM", "USD", "US Dollar", "$"),
        WorldCurrencyOption("Moldova", "MD", "MDL", "Moldovan Leu", "L"),
        WorldCurrencyOption("Monaco", "MC", "EUR", "Euro", "€"),
        WorldCurrencyOption("Mongolia", "MN", "MNT", "Mongolian Tögrög", "₮"),
        WorldCurrencyOption("Montenegro", "ME", "EUR", "Euro", "€"),
        WorldCurrencyOption("Morocco", "MA", "MAD", "Moroccan Dirham", "MAD"),
        WorldCurrencyOption("Mozambique", "MZ", "MZN", "Mozambican Metical", "MT"),
        WorldCurrencyOption("Myanmar", "MM", "MMK", "Myanmar Kyat", "K", aliases = "Burma"),
        WorldCurrencyOption("Namibia", "NA", "NAD", "Namibian Dollar", "N$"),
        WorldCurrencyOption("Nauru", "NR", "AUD", "Australian Dollar", "A$"),
        WorldCurrencyOption("Nepal", "NP", "NPR", "Nepalese Rupee", "रू", useIndianGrouping = true, aliases = "Kathmandu Nepali"),
        WorldCurrencyOption("Netherlands", "NL", "EUR", "Euro", "€", aliases = "Holland Amsterdam"),
        WorldCurrencyOption("New Zealand", "NZ", "NZD", "New Zealand Dollar", "NZ$"),
        WorldCurrencyOption("Nicaragua", "NI", "NIO", "Nicaraguan Córdoba", "C$"),
        WorldCurrencyOption("Niger", "NE", "XOF", "West African CFA Franc", "CFA", zeroDecimal = true),
        WorldCurrencyOption("Nigeria", "NG", "NGN", "Nigerian Naira", "₦", aliases = "Lagos Naira"),
        WorldCurrencyOption("North Korea", "KP", "KPW", "North Korean Won", "₩"),
        WorldCurrencyOption("North Macedonia", "MK", "MKD", "Macedonian Denar", "ден"),
        WorldCurrencyOption("Norway", "NO", "NOK", "Norwegian Krone", "kr"),
        WorldCurrencyOption("Oman", "OM", "OMR", "Omani Rial", "RO", aliases = "Muscat"),
        WorldCurrencyOption("Pakistan", "PK", "PKR", "Pakistani Rupee", "₨", useIndianGrouping = true, aliases = "Karachi Lahore"),
        WorldCurrencyOption("Palau", "PW", "USD", "US Dollar", "$"),
        WorldCurrencyOption("Palestine", "PS", "ILS", "Israeli New Shekel", "₪"),
        WorldCurrencyOption("Panama", "PA", "PAB", "Panamanian Balboa", "B/."),
        WorldCurrencyOption("Papua New Guinea", "PG", "PGK", "Papua New Guinean Kina", "K"),
        WorldCurrencyOption("Paraguay", "PY", "PYG", "Paraguayan Guaraní", "₲", zeroDecimal = true),
        WorldCurrencyOption("Peru", "PE", "PEN", "Peruvian Sol", "S/"),
        WorldCurrencyOption("Philippines", "PH", "PHP", "Philippine Peso", "₱", aliases = "Manila"),
        WorldCurrencyOption("Poland", "PL", "PLN", "Polish Złoty", "zł"),
        WorldCurrencyOption("Portugal", "PT", "EUR", "Euro", "€"),
        WorldCurrencyOption("Qatar", "QA", "QAR", "Qatari Riyal", "QR", aliases = "Doha"),
        WorldCurrencyOption("Romania", "RO", "RON", "Romanian Leu", "lei"),
        WorldCurrencyOption("Russia", "RU", "RUB", "Russian Ruble", "₽", aliases = "Moscow"),
        WorldCurrencyOption("Rwanda", "RW", "RWF", "Rwandan Franc", "RF", zeroDecimal = true),
        WorldCurrencyOption("Saint Kitts and Nevis", "KN", "XCD", "East Caribbean Dollar", "EC$"),
        WorldCurrencyOption("Saint Lucia", "LC", "XCD", "East Caribbean Dollar", "EC$"),
        WorldCurrencyOption("Saint Vincent and the Grenadines", "VC", "XCD", "East Caribbean Dollar", "EC$"),
        WorldCurrencyOption("Samoa", "WS", "WST", "Samoan Tālā", "WS$"),
        WorldCurrencyOption("San Marino", "SM", "EUR", "Euro", "€"),
        WorldCurrencyOption("São Tomé and Príncipe", "ST", "STN", "Dobra", "Db"),
        WorldCurrencyOption("Saudi Arabia", "SA", "SAR", "Saudi Riyal", "﷼", aliases = "Riyadh Jeddah Mecca Riyal KSA"),
        WorldCurrencyOption("Senegal", "SN", "XOF", "West African CFA Franc", "CFA", zeroDecimal = true),
        WorldCurrencyOption("Serbia", "RS", "RSD", "Serbian Dinar", "дин"),
        WorldCurrencyOption("Seychelles", "SC", "SCR", "Seychellois Rupee", "₨"),
        WorldCurrencyOption("Sierra Leone", "SL", "SLE", "Sierra Leonean Leone", "Le"),
        WorldCurrencyOption("Singapore", "SG", "SGD", "Singapore Dollar", "S$"),
        WorldCurrencyOption("Slovakia", "SK", "EUR", "Euro", "€"),
        WorldCurrencyOption("Slovenia", "SI", "EUR", "Euro", "€"),
        WorldCurrencyOption("Solomon Islands", "SB", "SBD", "Solomon Islands Dollar", "SI$"),
        WorldCurrencyOption("Somalia", "SO", "SOS", "Somali Shilling", "Sh"),
        WorldCurrencyOption("South Africa", "ZA", "ZAR", "South African Rand", "R"),
        WorldCurrencyOption("South Korea", "KR", "KRW", "South Korean Won", "₩", zeroDecimal = true, aliases = "Seoul Korea"),
        WorldCurrencyOption("South Sudan", "SS", "SSP", "South Sudanese Pound", "£"),
        WorldCurrencyOption("Spain", "ES", "EUR", "Euro", "€", aliases = "Madrid"),
        WorldCurrencyOption("Sri Lanka", "LK", "LKR", "Sri Lankan Rupee", "Rs", useIndianGrouping = true, aliases = "Colombo"),
        WorldCurrencyOption("Sudan", "SD", "SDG", "Sudanese Pound", "SDG"),
        WorldCurrencyOption("Suriname", "SR", "SRD", "Surinamese Dollar", "$"),
        WorldCurrencyOption("Sweden", "SE", "SEK", "Swedish Krona", "kr"),
        WorldCurrencyOption("Switzerland", "CH", "CHF", "Swiss Franc", "CHF", aliases = "Zurich"),
        WorldCurrencyOption("Syria", "SY", "SYP", "Syrian Pound", "£S"),
        WorldCurrencyOption("Taiwan", "TW", "TWD", "New Taiwan Dollar", "NT$"),
        WorldCurrencyOption("Tajikistan", "TJ", "TJS", "Tajikistani Somoni", "SM"),
        WorldCurrencyOption("Tanzania", "TZ", "TZS", "Tanzanian Shilling", "TSh"),
        WorldCurrencyOption("Thailand", "TH", "THB", "Thai Baht", "฿", aliases = "Bangkok Baht"),
        WorldCurrencyOption("Timor-Leste", "TL", "USD", "US Dollar", "$", aliases = "East Timor"),
        WorldCurrencyOption("Togo", "TG", "XOF", "West African CFA Franc", "CFA", zeroDecimal = true),
        WorldCurrencyOption("Tonga", "TO", "TOP", "Tongan Paʻanga", "T$"),
        WorldCurrencyOption("Trinidad and Tobago", "TT", "TTD", "Trinidad & Tobago Dollar", "TT$"),
        WorldCurrencyOption("Tunisia", "TN", "TND", "Tunisian Dinar", "DT"),
        WorldCurrencyOption("Turkey", "TR", "TRY", "Turkish Lira", "₺", aliases = "Türkiye Istanbul"),
        WorldCurrencyOption("Turkmenistan", "TM", "TMT", "Turkmenistani Manat", "m"),
        WorldCurrencyOption("Tuvalu", "TV", "AUD", "Australian Dollar", "A$"),
        WorldCurrencyOption("Uganda", "UG", "UGX", "Ugandan Shilling", "USh", zeroDecimal = true),
        WorldCurrencyOption("Ukraine", "UA", "UAH", "Ukrainian Hryvnia", "₴"),
        WorldCurrencyOption("United Arab Emirates", "AE", "AED", "UAE Dirham", "د.إ", aliases = "Dubai Abu Dhabi UAE Dirham"),
        WorldCurrencyOption("United Kingdom", "GB", "GBP", "British Pound Sterling", "£", aliases = "UK Britain England London Pound"),
        WorldCurrencyOption("United States", "US", "USD", "US Dollar", "$", aliases = "USA America Dollar US"),
        WorldCurrencyOption("Uruguay", "UY", "UYU", "Uruguayan Peso", "${'$'}U"),
        WorldCurrencyOption("Uzbekistan", "UZ", "UZS", "Uzbekistani Soʻm", "soʻm"),
        WorldCurrencyOption("Vanuatu", "VU", "VUV", "Vanuatu Vatu", "VT", zeroDecimal = true),
        WorldCurrencyOption("Vatican City", "VA", "EUR", "Euro", "€"),
        WorldCurrencyOption("Venezuela", "VE", "VES", "Venezuelan Bolívar", "Bs."),
        WorldCurrencyOption("Vietnam", "VN", "VND", "Vietnamese Đồng", "₫", zeroDecimal = true, aliases = "Hanoi"),
        WorldCurrencyOption("Yemen", "YE", "YER", "Yemeni Rial", "﷼"),
        WorldCurrencyOption("Zambia", "ZM", "ZMW", "Zambian Kwacha", "ZK"),
        WorldCurrencyOption("Zimbabwe", "ZW", "ZWG", "Zimbabwe Gold", "ZiG")
    )

    val popularCountries: List<WorldCurrencyOption> by lazy {
        popularCountryCodes.mapNotNull { code -> allCountries.firstOrNull { it.countryCode == code } }
    }

    /**
     * Resolves a stored preference string such as "INR (₹)", "USD ($)", "US|USD ($)",
     * or bare ISO code like "USD" into its WorldCurrencyOption, defaulting to India (INR ₹).
     */
    fun resolve(stored: String?): WorldCurrencyOption {
        val raw = stored?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("None", ignoreCase = true)) return DEFAULT_INR

        // Support optional country-tagged format "CC|CODE (SYM)" so e.g. Germany EUR vs France EUR keeps country flag
        if (raw.contains("|")) {
            val cc = raw.substringBefore("|").trim().uppercase(Locale.ROOT)
            allCountries.firstOrNull { it.countryCode == cc }?.let { return it }
        }

        // Exact settingValue match (e.g. "INR (₹)", "USD ($)", "AED (د.إ)")
        val codeToken = raw.substringBefore(" ").trim().uppercase(Locale.ROOT)
        // Prefer primary canonical country for shared currencies (US for USD, EU for EUR, GB for GBP, AU for AUD)
        when (codeToken) {
            "INR" -> return DEFAULT_INR
            "USD" -> allCountries.firstOrNull { it.countryCode == "US" }?.let { return it }
            "EUR" -> allCountries.firstOrNull { it.countryCode == "EU" }?.let { return it }
            "GBP" -> allCountries.firstOrNull { it.countryCode == "GB" }?.let { return it }
            "AUD" -> allCountries.firstOrNull { it.countryCode == "AU" }?.let { return it }
            "CHF" -> allCountries.firstOrNull { it.countryCode == "CH" }?.let { return it }
        }

        allCountries.firstOrNull { it.settingValue.equals(raw, ignoreCase = true) }?.let { return it }
        allCountries.firstOrNull { it.currencyCode.equals(codeToken, ignoreCase = true) }?.let { return it }
        return DEFAULT_INR
    }

    fun resolveNullable(stored: String?): WorldCurrencyOption? {
        val raw = stored?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("None", ignoreCase = true)) return null
        return resolve(raw)
    }

    fun formatPreferenceLabel(stored: String?): String {
        val raw = stored?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("None", ignoreCase = true)) return "None"
        val option = resolve(raw)
        return "${option.flag} ${option.currencyCode} (${option.symbol})"
    }

    fun encodePreference(option: WorldCurrencyOption): String =
        if (option.countryCode == "IN") "INR (₹)" else "${option.countryCode}|${option.settingValue}"

    fun search(query: String): List<WorldCurrencyOption> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return allCountries
        return allCountries.filter { it.matchesQuery(q) }
    }
}
