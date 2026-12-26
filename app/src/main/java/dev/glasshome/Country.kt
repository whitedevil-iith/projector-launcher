package dev.glasshome

/** A country with its own Netflix Top 10. Plain Kotlin, so it can be tested without a device. */
class Country private constructor(val code: String, val page: String) {
    /** As it reads after "in". */
    val name: String = when (code) {
        "GB" -> "the UK"; "US" -> "the US"; "AE" -> "the UAE"; "RE" -> "Réunion"
        else -> (if (code in setOf("BS", "DO", "MV", "NL", "PH")) "the " else "") +
            page.split('-').joinToString(" ") { if (it == "and") it else it.replaceFirstChar(Char::uppercase) }
    }

    companion object {
        /**
         * Page names from Netflix's own list. They are not guessed, because for a name it does not know Netflix
         * answers with the worldwide list instead of an error. Russia is left out: its list ended in 2022.
         */
        val ALL: Map<String, Country> = ("AE=united-arab-emirates AR=argentina AT=austria AU=australia BD=bangladesh BE=belgium BG=bulgaria BH=bahrain " +
            "BO=bolivia BR=brazil BS=bahamas CA=canada CH=switzerland CL=chile CO=colombia CR=costa-rica CY=cyprus CZ=czechia DE=germany DK=denmark " +
            "DO=dominican-republic EC=ecuador EE=estonia EG=egypt ES=spain FI=finland FR=france GB=united-kingdom GP=guadeloupe GR=greece GT=guatemala " +
            "HK=hong-kong HN=honduras HR=croatia HU=hungary ID=indonesia IE=ireland IL=israel IN=india IS=iceland IT=italy JM=jamaica JO=jordan JP=japan " +
            "KE=kenya KR=south-korea KW=kuwait LB=lebanon LK=sri-lanka LT=lithuania LU=luxembourg LV=latvia MA=morocco MQ=martinique MT=malta MU=mauritius " +
            "MV=maldives MX=mexico MY=malaysia NC=new-caledonia NG=nigeria NI=nicaragua NL=netherlands NO=norway NZ=new-zealand OM=oman PA=panama PE=peru " +
            "PH=philippines PK=pakistan PL=poland PT=portugal PY=paraguay QA=qatar RE=reunion RO=romania RS=serbia SA=saudi-arabia SE=sweden SG=singapore " +
            "SI=slovenia SK=slovakia SV=el-salvador TH=thailand TR=turkiye TT=trinidad-and-tobago TW=taiwan UA=ukraine US=united-states UY=uruguay " +
            "VE=venezuela VN=vietnam ZA=south-africa").split(' ').map { it.split('=') }.associate { (code, page) -> code to Country(code, page) }
    }
}
