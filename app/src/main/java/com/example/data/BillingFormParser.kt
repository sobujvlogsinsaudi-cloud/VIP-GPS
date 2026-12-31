package com.example.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

internal data class BillingFormSubmission(
    val actionUrl: String,
    val method: String,
    val fields: List<Pair<String, String>>,
    val csrfToken: String? = null
)

internal object BillingFormParser {

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val FORM_REGEX = Regex(
        """<form\b([^>]*)>(.*?)</form>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val INPUT_REGEX = Regex("""<input\b([^>]+)>""", RegexOption.IGNORE_CASE)
    private val SELECT_REGEX = Regex(
        """<select\b([^>]*)>(.*?)</select>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val OPTION_REGEX = Regex(
        """<option\b([^>]*)>(.*?)</option>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val META_CSRF_REGEX = Regex(
        """<meta\b[^>]*name=["']csrf-token["'][^>]*content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val META_CSRF_REV_REGEX = Regex(
        """<meta\b[^>]*content=["']([^"']+)["'][^>]*name=["']csrf-token["']""",
        RegexOption.IGNORE_CASE
    )

    internal fun buildPaymentParams(
        apiHash: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        includePostArrayAliases: Boolean
    ): List<Pair<String, String>> {
        val params = mutableListOf<Pair<String, String>>()
        if (apiHash.isNotBlank()) {
            params += "user_api_hash" to apiHash
        }
        val primary = vehicles.firstOrNull()
        if (vehicles.size == 1 && primary != null) {
            params += "device_id" to primary.id.toString()
            if (primary.imei.isNotBlank()) {
                params += "imei" to primary.imei
            }
        } else if (vehicles.size > 1) {
            val idsCsv = vehicles.joinToString(",") { it.id.toString() }
            // Omit single `device_id` when paying multiple vehicles so backend does not override the batch
            params += "device_ids" to idsCsv
            vehicles.forEach { v ->
                params += "devices[]" to v.id.toString()
                if (includePostArrayAliases) {
                    params += "device_id[]" to v.id.toString()
                }
            }
        }
        if (periodMonths != null && periodMonths > 0) {
            params += "months" to periodMonths.toString()
            params += "period" to periodMonths.toString()
            params += "duration_months" to periodMonths.toString()
            if (periodMonths >= 12) {
                params += "duration" to "year"
                params += "duration_type" to "years"
                params += "duration_value" to (periodMonths / 12).coerceAtLeast(1).toString()
                params += "billing_cycle" to "yearly"
            } else {
                params += "duration" to "month"
                params += "duration_type" to "months"
                params += "duration_value" to periodMonths.toString()
                params += "billing_cycle" to "monthly"
            }
        }
        return params
    }

    internal enum class ApiPayParamMode {
        MINIMAL_MONTHS,
        YEARLY_CLEAN_MONTHS,
        YEARLY_DAYS_AND_YEARS,
        YEARLY_EXPLICIT,
        YEARLY_SINGULAR_TEXT,
        CLEAN_NUMERIC,
        TEXT_PERIOD,
        DURATION_VALUE_TYPE,
        FULL_COMPAT,
        GATEWAY_PAYSTATION,
        MULTI_DEVICES_PAYSTATION,
        MULTI_SINGULAR_DEVICE_ID_ARRAY,
        CLEAN_DEVICE_ID_ONLY,
        MULTI_ARRAY_DEVICES,
        MULTI_ARRAY_IDS,
        MULTI_CSV_DEVICE_IDS,
        MULTI_CSV_DEVICES,
        MULTI_DEVICE_COMMA,
        LEGACY_MINIMAL
    }

    internal fun buildCompactWebPaymentParams(
        apiHash: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        serverPlanId: String? = null
    ): List<Pair<String, String>> {
        val params = mutableListOf<Pair<String, String>>()
        if (apiHash.isNotBlank()) {
            params += "user_api_hash" to apiHash
        }
        val cleanVehicles = vehicles.filter { it.id > 0L }.distinctBy { it.id }
        val primary = cleanVehicles.firstOrNull()
        if (cleanVehicles.size == 1 && primary != null) {
            params += "device_id" to primary.id.toString()
            if (primary.imei.isNotBlank()) {
                params += "imei" to primary.imei
            }
        } else if (cleanVehicles.size > 1) {
            params += "device_ids" to cleanVehicles.joinToString(",") { it.id.toString() }
        }
        if (periodMonths != null && periodMonths > 0) {
            val isYear = periodMonths >= 12
            val yearsCount = (periodMonths / 12).coerceAtLeast(1).toString()
            params += "months" to periodMonths.toString()
            params += "period" to periodMonths.toString()
            params += "duration_months" to periodMonths.toString()
            params += "duration_type" to if (isYear) "years" else "months"
            params += "duration_value" to if (isYear) yearsCount else periodMonths.toString()
            params += "duration" to if (isYear) "year" else "month"
            params += "billing_cycle" to if (isYear) "yearly" else "monthly"
            params += "plan_type" to if (isYear) "yearly" else "monthly"
            params += "type" to if (isYear) "yearly" else "monthly"
            if (isYear) {
                params += "years" to yearsCount
                params += "year" to yearsCount
                params += "yearly" to "1"
                params += "is_yearly" to "1"
                params += "annual" to "1"
                params += "is_annual" to "1"
            }
            if (!serverPlanId.isNullOrBlank()) {
                params += "plan_id" to serverPlanId
                params += "device_plan_id" to serverPlanId
                params += "billing_plan_id" to serverPlanId
            }
        }
        return params
    }

    internal fun buildCleanApiPaymentParams(
        apiHash: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        mode: ApiPayParamMode,
        includePostArrayAliases: Boolean = false,
        serverPlanId: String? = null
    ): List<Pair<String, String>> {
        val cleanVehicles = vehicles.filter { it.id > 0L }.distinctBy { it.id }
        if (mode == ApiPayParamMode.FULL_COMPAT) {
            return buildPaymentParams(
                apiHash = apiHash,
                vehicles = cleanVehicles,
                periodMonths = periodMonths,
                includePostArrayAliases = includePostArrayAliases
            )
        }
        val params = mutableListOf<Pair<String, String>>()
        if (apiHash.isNotBlank()) {
            params += "user_api_hash" to apiHash
        }
        val primary = cleanVehicles.firstOrNull()
        val idsCsv = cleanVehicles.joinToString(",") { it.id.toString() }
        when {
            cleanVehicles.size == 1 && primary != null -> {
                params += "device_id" to primary.id.toString()
                if (mode != ApiPayParamMode.CLEAN_DEVICE_ID_ONLY && primary.imei.isNotBlank()) {
                    params += "imei" to primary.imei
                }
            }
            cleanVehicles.size > 1 -> {
                when (mode) {
                    ApiPayParamMode.MINIMAL_MONTHS,
                    ApiPayParamMode.YEARLY_DAYS_AND_YEARS,
                    ApiPayParamMode.CLEAN_NUMERIC,
                    ApiPayParamMode.DURATION_VALUE_TYPE -> {
                        // Pure PHP array `device_ids[]` (never mix with scalar `device_ids`)
                        cleanVehicles.forEach { v -> params += "device_ids[]" to v.id.toString() }
                    }
                    ApiPayParamMode.MULTI_ARRAY_DEVICES,
                    ApiPayParamMode.MULTI_DEVICES_PAYSTATION,
                    ApiPayParamMode.YEARLY_CLEAN_MONTHS,
                    ApiPayParamMode.YEARLY_EXPLICIT,
                    ApiPayParamMode.YEARLY_SINGULAR_TEXT -> {
                        // Pure GPSWOX `devices[]` array
                        cleanVehicles.forEach { v -> params += "devices[]" to v.id.toString() }
                    }
                    ApiPayParamMode.MULTI_SINGULAR_DEVICE_ID_ARRAY -> {
                        cleanVehicles.forEach { v -> params += "device_id[]" to v.id.toString() }
                    }
                    ApiPayParamMode.MULTI_ARRAY_IDS -> {
                        cleanVehicles.forEach { v -> params += "ids[]" to v.id.toString() }
                    }
                    ApiPayParamMode.MULTI_CSV_DEVICE_IDS,
                    ApiPayParamMode.TEXT_PERIOD,
                    ApiPayParamMode.GATEWAY_PAYSTATION,
                    ApiPayParamMode.CLEAN_DEVICE_ID_ONLY -> {
                        // Pure comma-separated `device_ids` string (never mix with `device_ids[]`)
                        params += "device_ids" to idsCsv
                    }
                    ApiPayParamMode.MULTI_CSV_DEVICES -> {
                        params += "devices" to idsCsv
                        params += "device" to idsCsv
                    }
                    ApiPayParamMode.MULTI_DEVICE_COMMA -> {
                        params += "device_id" to idsCsv
                        params += "ids" to idsCsv
                    }
                    ApiPayParamMode.LEGACY_MINIMAL -> {
                        if (primary != null) {
                            params += "device_id" to primary.id.toString()
                        }
                    }
                    ApiPayParamMode.FULL_COMPAT -> Unit
                }
            }
        }
        if (mode != ApiPayParamMode.LEGACY_MINIMAL && periodMonths != null && periodMonths > 0) {
            val isYear = periodMonths >= 12
            val yearsCount = (periodMonths / 12).coerceAtLeast(1).toString()
            when (mode) {
                ApiPayParamMode.MINIMAL_MONTHS -> {
                    params += "months" to periodMonths.toString()
                }
                ApiPayParamMode.YEARLY_CLEAN_MONTHS -> {
                    // Clean month-based yearly parameters without duration_value=1 or plan="yearly" overrides
                    params += "months" to periodMonths.toString()
                    params += "month" to periodMonths.toString()
                    params += "duration_months" to periodMonths.toString()
                    params += "period" to periodMonths.toString()
                    params += "period_months" to periodMonths.toString()
                    params += "total_months" to periodMonths.toString()
                    params += "duration" to periodMonths.toString()
                    params += "duration_type" to "months"
                    params += "duration_value" to periodMonths.toString()
                    if (isYear) {
                        params += "billing_cycle" to "yearly"
                        params += "type" to "yearly"
                        params += "plan_type" to "yearly"
                        params += "billing_type" to "yearly"
                        params += "renewal_type" to "yearly"
                        params += "package" to "yearly"
                        params += "yearly" to "1"
                        params += "is_yearly" to "1"
                        params += "annual" to "1"
                    }
                    if (!serverPlanId.isNullOrBlank()) {
                        params += "plan_id" to serverPlanId
                        params += "device_plan_id" to serverPlanId
                        params += "billing_plan_id" to serverPlanId
                        params += "plan" to serverPlanId
                    }
                    params += "gateway" to "paystation"
                    params += "payment_gateway" to "paystation"
                }
                ApiPayParamMode.YEARLY_DAYS_AND_YEARS -> {
                    val daysCount = (periodMonths * 30).coerceAtLeast(if (isYear) 365 else 30)
                    params += "months" to periodMonths.toString()
                    params += "period" to periodMonths.toString()
                    params += "days" to (if (isYear) "365" else daysCount.toString())
                    if (isYear) {
                        params += "years" to yearsCount
                        params += "yearly" to "1"
                        params += "is_yearly" to "1"
                        params += "billing_cycle" to "yearly"
                    }
                    if (!serverPlanId.isNullOrBlank()) {
                        params += "plan_id" to serverPlanId
                        params += "device_plan_id" to serverPlanId
                        params += "billing_plan_id" to serverPlanId
                    }
                    params += "gateway" to "paystation"
                    params += "payment_gateway" to "paystation"
                }
                ApiPayParamMode.YEARLY_EXPLICIT -> {
                    params += "months" to periodMonths.toString()
                    params += "month" to periodMonths.toString()
                    params += "duration_months" to periodMonths.toString()
                    params += "period" to periodMonths.toString()
                    params += "years" to if (isYear) yearsCount else "0"
                    params += "year" to if (isYear) yearsCount else "0"
                    params += "yearly" to if (isYear) "1" else "0"
                    params += "is_yearly" to if (isYear) "1" else "0"
                    params += "annual" to if (isYear) "1" else "0"
                    params += "is_annual" to if (isYear) "1" else "0"
                    params += "duration" to if (isYear) "year" else "month"
                    params += "duration_type" to if (isYear) "years" else "months"
                    params += "duration_value" to if (isYear) yearsCount else periodMonths.toString()
                    params += "billing_cycle" to if (isYear) "yearly" else "monthly"
                    params += "cycle" to if (isYear) "yearly" else "monthly"
                    params += "plan_type" to if (isYear) "yearly" else "monthly"
                    params += "type" to if (isYear) "yearly" else "monthly"
                    params += "plan" to (serverPlanId?.takeIf { it.isNotBlank() } ?: if (isYear) "yearly" else "monthly")
                    if (!serverPlanId.isNullOrBlank()) {
                        params += "plan_id" to serverPlanId
                        params += "device_plan_id" to serverPlanId
                        params += "billing_plan_id" to serverPlanId
                    }
                    params += "gateway" to "paystation"
                    params += "payment_gateway" to "paystation"
                    params += "payment_method" to "paystation"
                }
                ApiPayParamMode.YEARLY_SINGULAR_TEXT -> {
                    params += "months" to periodMonths.toString()
                    params += "month" to periodMonths.toString()
                    params += "duration_months" to periodMonths.toString()
                    params += "period" to if (isYear) "yearly" else "monthly"
                    params += "duration" to periodMonths.toString()
                    params += "duration_type" to if (isYear) "year" else "month"
                    params += "duration_value" to if (isYear) yearsCount else periodMonths.toString()
                    params += "billing_cycle" to if (isYear) "yearly" else "monthly"
                    params += "plan_type" to if (isYear) "yearly" else "monthly"
                    params += "type" to if (isYear) "yearly" else "monthly"
                    params += "years" to if (isYear) yearsCount else "0"
                    params += "year" to if (isYear) yearsCount else "0"
                    params += "yearly" to if (isYear) "1" else "0"
                    params += "is_yearly" to if (isYear) "1" else "0"
                    if (!serverPlanId.isNullOrBlank()) {
                        params += "plan_id" to serverPlanId
                        params += "device_plan_id" to serverPlanId
                        params += "billing_plan_id" to serverPlanId
                    }
                    params += "gateway" to "paystation"
                    params += "payment_gateway" to "paystation"
                    params += "payment_method" to "paystation"
                }
                ApiPayParamMode.CLEAN_NUMERIC,
                ApiPayParamMode.CLEAN_DEVICE_ID_ONLY,
                ApiPayParamMode.MULTI_ARRAY_DEVICES,
                ApiPayParamMode.MULTI_SINGULAR_DEVICE_ID_ARRAY,
                ApiPayParamMode.MULTI_CSV_DEVICE_IDS,
                ApiPayParamMode.MULTI_DEVICE_COMMA -> {
                    params += "months" to periodMonths.toString()
                    params += "period" to periodMonths.toString()
                    params += "duration" to periodMonths.toString()
                    if (isYear) {
                        params += "duration_months" to periodMonths.toString()
                        params += "duration_type" to "years"
                        params += "duration_value" to yearsCount
                        params += "billing_cycle" to "yearly"
                        params += "plan_type" to "yearly"
                        params += "type" to "yearly"
                        params += "years" to yearsCount
                        params += "yearly" to "1"
                        params += "is_yearly" to "1"
                        if (!serverPlanId.isNullOrBlank()) {
                            params += "plan_id" to serverPlanId
                            params += "device_plan_id" to serverPlanId
                            params += "billing_plan_id" to serverPlanId
                        }
                    }
                }
                ApiPayParamMode.GATEWAY_PAYSTATION,
                ApiPayParamMode.MULTI_DEVICES_PAYSTATION,
                ApiPayParamMode.MULTI_ARRAY_IDS,
                ApiPayParamMode.MULTI_CSV_DEVICES -> {
                    params += "months" to periodMonths.toString()
                    params += "period" to periodMonths.toString()
                    params += "duration" to periodMonths.toString()
                    params += "duration_months" to periodMonths.toString()
                    params += "duration_type" to if (isYear) "years" else "months"
                    params += "duration_value" to if (isYear) yearsCount else periodMonths.toString()
                    params += "billing_cycle" to if (isYear) "yearly" else "monthly"
                    params += "plan_type" to if (isYear) "yearly" else "monthly"
                    params += "type" to if (isYear) "yearly" else "monthly"
                    if (isYear) {
                        params += "years" to yearsCount
                        params += "yearly" to "1"
                        params += "is_yearly" to "1"
                    }
                    if (!serverPlanId.isNullOrBlank()) {
                        params += "plan_id" to serverPlanId
                        params += "device_plan_id" to serverPlanId
                        params += "billing_plan_id" to serverPlanId
                    }
                    params += "gateway" to "paystation"
                    params += "payment_gateway" to "paystation"
                    params += "payment_method" to "paystation"
                }
                ApiPayParamMode.TEXT_PERIOD -> {
                    params += "months" to periodMonths.toString()
                    params += "duration_months" to periodMonths.toString()
                    params += "period" to if (isYear) "yearly" else "monthly"
                    params += "duration" to if (isYear) "year" else "month"
                    params += "duration_type" to if (isYear) "years" else "months"
                    params += "duration_value" to if (isYear) yearsCount else periodMonths.toString()
                    params += "type" to if (isYear) "yearly" else "monthly"
                    params += "plan_type" to if (isYear) "yearly" else "monthly"
                    params += "billing_cycle" to if (isYear) "yearly" else "monthly"
                    params += "plan" to (serverPlanId?.takeIf { it.isNotBlank() } ?: if (isYear) "yearly" else "monthly")
                    if (!serverPlanId.isNullOrBlank()) {
                        params += "plan_id" to serverPlanId
                        params += "device_plan_id" to serverPlanId
                    }
                    if (isYear) {
                        params += "years" to yearsCount
                        params += "yearly" to "1"
                        params += "is_yearly" to "1"
                    }
                }
                ApiPayParamMode.DURATION_VALUE_TYPE -> {
                    val effectivePlanId = serverPlanId?.takeIf { it.isNotBlank() } ?: periodMonths.toString()
                    params += "months" to periodMonths.toString()
                    params += "duration_months" to periodMonths.toString()
                    params += "duration_type" to if (isYear) "years" else "months"
                    params += "duration_value" to if (isYear) yearsCount else periodMonths.toString()
                    params += "billing_cycle" to if (isYear) "yearly" else "monthly"
                    params += "plan_id" to effectivePlanId
                    params += "device_plan_id" to effectivePlanId
                    params += "plan" to effectivePlanId
                    if (isYear) {
                        params += "years" to yearsCount
                        params += "yearly" to "1"
                        params += "is_yearly" to "1"
                    }
                }
                ApiPayParamMode.FULL_COMPAT,
                ApiPayParamMode.LEGACY_MINIMAL -> Unit
            }
        }
        return params
    }

    internal fun buildCleanApiPaymentJson(
        apiHash: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        gateway: String? = null,
        serverPlanId: String? = null
    ): String {
        fun esc(s: String): String = s
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
        val fields = mutableListOf<String>()
        if (apiHash.isNotBlank()) {
            fields += "\"user_api_hash\":\"${esc(apiHash)}\""
        }
        val primary = vehicles.firstOrNull()
        if (vehicles.size == 1 && primary != null) {
            fields += "\"device_id\":${primary.id}"
            if (primary.imei.isNotBlank()) {
                fields += "\"imei\":\"${esc(primary.imei)}\""
            }
        } else if (vehicles.size > 1) {
            val idsJsonArray = vehicles.joinToString(prefix = "[", postfix = "]", separator = ",") { it.id.toString() }
            fields += "\"device_ids\":$idsJsonArray"
            fields += "\"devices\":$idsJsonArray"
        }
        if (periodMonths != null && periodMonths > 0) {
            fields += "\"months\":$periodMonths"
            fields += "\"duration_months\":$periodMonths"
            fields += "\"period\":$periodMonths"
            fields += "\"duration\":$periodMonths"
            if (periodMonths >= 12) {
                val yearsCount = (periodMonths / 12).coerceAtLeast(1)
                fields += "\"years\":$yearsCount"
                fields += "\"days\":365"
                fields += "\"yearly\":1"
                fields += "\"is_yearly\":1"
                fields += "\"duration_type\":\"years\""
                fields += "\"duration_value\":$yearsCount"
                fields += "\"billing_cycle\":\"yearly\""
                fields += "\"plan_type\":\"yearly\""
                fields += "\"type\":\"yearly\""
            } else {
                fields += "\"duration_type\":\"months\""
                fields += "\"duration_value\":$periodMonths"
                fields += "\"billing_cycle\":\"monthly\""
            }
        }
        if (!serverPlanId.isNullOrBlank()) {
            val cleanPlan = esc(serverPlanId.trim())
            val numericPlan = cleanPlan.toLongOrNull()
            if (numericPlan != null) {
                fields += "\"plan_id\":$numericPlan"
                fields += "\"device_plan_id\":$numericPlan"
            } else {
                fields += "\"plan_id\":\"$cleanPlan\""
                fields += "\"device_plan_id\":\"$cleanPlan\""
            }
        }
        if (!gateway.isNullOrBlank()) {
            val cleanGw = esc(gateway.trim())
            fields += "\"gateway\":\"$cleanGw\""
            fields += "\"payment_gateway\":\"$cleanGw\""
            fields += "\"payment_method\":\"$cleanGw\""
        }
        return fields.joinToString(prefix = "{", postfix = "}", separator = ",")
    }

    internal fun extractBillingFormSubmissions(
        html: String,
        pageUrl: String,
        baseGatewayUrl: String,
        vehicles: List<FleetVehicle>,
        periodMonths: Int?,
        serverPlanId: String? = null
    ): List<BillingFormSubmission> {
        if (html.isBlank()) return emptyList()
        val csrfMeta = META_CSRF_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: META_CSRF_REV_REGEX.find(html)?.groupValues?.getOrNull(1)

        val candidates = mutableListOf<Pair<Int, BillingFormSubmission>>()
        for (formMatch in FORM_REGEX.findAll(html)) {
            val attrs = formMatch.groupValues[1]
            val body = formMatch.groupValues[2]
            val combinedLower = (attrs + " " + body).lowercase(Locale.US)
            if (combinedLower.contains("name=\"password\"") ||
                combinedLower.contains("type=\"password\"") ||
                combinedLower.contains("/logout") ||
                combinedLower.contains("/login")
            ) {
                continue
            }

            val rawAction = extractAttr(attrs, "action").orEmpty().trim()
            val rawMethod = extractAttr(attrs, "method").orEmpty().trim().uppercase(Locale.US)
            val resolvedAction = resolveFormAction(rawAction, pageUrl, baseGatewayUrl) ?: continue

            var score = 0
            val actionLower = resolvedAction.lowercase(Locale.US)
            if (actionLower.contains("global_track") || actionLower.contains("global-track") ||
                actionLower.contains("globaltrack") || combinedLower.contains("global track security") ||
                combinedLower.contains("global_track_security") || combinedLower.contains("global-track-security")
            ) {
                score += 150
            }
            if (actionLower.contains("paystation") || combinedLower.contains("paystation")) {
                score += 110
            }
            if (actionLower.contains("checkout") || actionLower.contains("order") || actionLower.contains("pay")) {
                score += 45
            }
            if (actionLower.contains("subscri") || actionLower.contains("renew") || actionLower.contains("billing")) {
                score += 25
            }
            if (combinedLower.contains("plan") || combinedLower.contains("month") || combinedLower.contains("year")) {
                score += 15
            }
            if (combinedLower.contains("device") || combinedLower.contains("vehicle") || combinedLower.contains("object")) {
                score += 15
            }
            if (periodMonths != null && periodMonths > 0) {
                val wantYearForm = periodMonths >= 12
                val mentionsYearForm = combinedLower.contains("12 month") ||
                    combinedLower.contains("12 months") ||
                    combinedLower.contains("1 year") ||
                    combinedLower.contains("yearly") ||
                    combinedLower.contains("annual") ||
                    combinedLower.contains("১২ মাস") ||
                    combinedLower.contains("১ বছর")
                val mentionsMonthForm = (combinedLower.contains("1 month") ||
                    combinedLower.contains("monthly") ||
                    combinedLower.contains("১ মাস")) && !combinedLower.contains("12")
                if (wantYearForm) {
                    if (mentionsYearForm) score += 120
                    if (mentionsMonthForm) score -= 80
                } else {
                    if (mentionsMonthForm) score += 90
                    if (mentionsYearForm) score -= 80
                }
            }
            if (score <= 0) continue

            val fields = mutableListOf<Pair<String, String>>()
            var formCsrf: String? = csrfMeta
            var matchedPlanField = false
            var matchedDeviceField = false
            var explicitMonthsFieldName: String? = null
            var hasExplicitPlanSelectOrRadio = false
            val deferredHiddenPlanFields = mutableListOf<Pair<String, String>>()

            // 1. Collect hidden & default inputs
            val radioGroups = linkedMapOf<String, MutableList<RadioOption>>()
            val deviceCheckboxNames = linkedSetOf<String>()
            val overriddenPeriodFieldNames = setOf(
                "months", "month", "period", "duration_months", "duration",
                "duration_type", "duration_value", "years", "year", "yearly",
                "is_yearly", "annual", "is_annual", "billing_cycle", "cycle", "plan_type"
            )

            val allInputs = INPUT_REGEX.findAll(body).toList()
            for ((inputIdx, inputMatch) in allInputs.withIndex()) {
                val iAttrs = inputMatch.groupValues[1]
                val name = extractAttr(iAttrs, "name")?.trim().takeIf { !it.isNullOrBlank() } ?: continue
                val type = extractAttr(iAttrs, "type")?.trim()?.lowercase(Locale.US) ?: "text"
                val value = extractAttr(iAttrs, "value").orEmpty()
                val lowerName = name.lowercase(Locale.US)

                if (type in setOf("submit", "button", "reset", "image", "file", "password")) continue
                if (lowerName == "_token" || lowerName == "csrf_token") {
                    if (value.isNotBlank()) formCsrf = value
                    fields += name to value
                    continue
                }
                if (periodMonths != null && periodMonths > 0 && lowerName in overriddenPeriodFieldNames) {
                    if (lowerName in setOf("months", "period", "duration_months")) {
                        explicitMonthsFieldName = name
                    }
                    // Strip server's default 1-month hidden values so step 5 injects the chosen period cleanly
                    continue
                }
                if (periodMonths != null && periodMonths > 0 &&
                    lowerName in setOf("plan_id", "plan", "device_plan_id", "billing_plan_id") &&
                    type == "hidden"
                ) {
                    deferredHiddenPlanFields += name to value
                    continue
                }
                if (type == "radio") {
                    val prevInputEnd = allInputs.getOrNull(inputIdx - 1)?.let { it.range.last + 1 } ?: 0
                    val nextInputStart = allInputs.getOrNull(inputIdx + 1)?.range?.first ?: body.length
                    val beforeWindow = body.substring(maxOf(prevInputEnd, inputMatch.range.first - 160), inputMatch.range.first)
                    val afterWindow = body.substring(inputMatch.range.last + 1, minOf(nextInputStart, inputMatch.range.last + 220))
                    val lastOpenLabel = beforeWindow.lastIndexOf("<label", ignoreCase = true)
                    val lastCloseLabel = beforeWindow.lastIndexOf("</label", ignoreCase = true)
                    val nextCloseLabel = afterWindow.indexOf("</label", ignoreCase = true)
                    val labelSnippet = if (lastOpenLabel >= 0 && lastOpenLabel > lastCloseLabel && nextCloseLabel >= 0) {
                        stripHtml(beforeWindow.substring(lastOpenLabel) + afterWindow.substring(0, nextCloseLabel))
                    } else {
                        val trailingUntilNextTag = stripHtml(
                            afterWindow.substringBefore("<label").substringBefore("</label")
                        )
                        if (trailingUntilNextTag.isNotBlank()) {
                            trailingUntilNextTag
                        } else {
                            stripHtml(beforeWindow + afterWindow)
                        }
                    }
                    radioGroups.getOrPut(name) { mutableListOf() }
                        .add(RadioOption(value = value, attrs = iAttrs, label = labelSnippet))
                    continue
                }
                if (type == "checkbox") {
                    if (looksLikeDeviceFieldName(lowerName)) {
                        deviceCheckboxNames += name
                    } else if (iAttrs.contains("checked", ignoreCase = true)) {
                        fields += name to value.ifBlank { "1" }
                    }
                    continue
                }
                if (looksLikeDeviceFieldName(lowerName)) {
                    // Populate with caller's vehicles later rather than leaving server defaults
                    continue
                }
                if (type == "hidden" || value.isNotBlank()) {
                    fields += name to value
                }
            }

            if (formCsrf != null && fields.none { it.first.equals("_token", ignoreCase = true) }) {
                fields += "_token" to formCsrf
            }

            // 2. Match <select> controls for plan/period and multi-device pickers
            for (selectMatch in SELECT_REGEX.findAll(body)) {
                val sAttrs = selectMatch.groupValues[1]
                val sBody = selectMatch.groupValues[2]
                val name = extractAttr(sAttrs, "name")?.trim().takeIf { !it.isNullOrBlank() } ?: continue
                val lowerName = name.lowercase(Locale.US)

                val options = OPTION_REGEX.findAll(sBody).map { om ->
                    val oAttrs = om.groupValues[1]
                    val oLabel = stripHtml(om.groupValues[2])
                    val oVal = extractAttr(oAttrs, "value") ?: oLabel
                    RadioOption(value = oVal, attrs = oAttrs, label = oLabel)
                }.toList()

                if (looksLikeDeviceFieldName(lowerName) && vehicles.isNotEmpty()) {
                    if (name.endsWith("[]") || vehicles.size == 1 || sAttrs.contains("multiple", ignoreCase = true)) {
                        vehicles.forEach { v -> fields += name to v.id.toString() }
                        matchedDeviceField = true
                    }
                    continue
                }

                val isGatewaySelect = looksLikeGatewayFieldName(lowerName) ||
                    options.any { opt ->
                        val l = (opt.value + " " + opt.label).lowercase(Locale.US)
                        l.contains("global track") || l.contains("paystation") ||
                            l.contains("sslcommerz") || l.contains("bkash")
                    }
                val isPlanOrDurationSelect = looksLikePlanOrDurationFieldName(lowerName) ||
                    options.any { opt ->
                        val l = opt.label.lowercase(Locale.US)
                        l.contains("month") || l.contains("year") || l.contains("annual") ||
                            l.contains("মাস") || l.contains("বছর")
                    }
                if (isPlanOrDurationSelect && options.isNotEmpty() && periodMonths != null && periodMonths > 0) {
                    val best = pickBestOptionForPeriod(options, periodMonths)
                    if (best != null) {
                        fields += name to best.value
                        matchedPlanField = true
                        if (lowerName.contains("plan")) hasExplicitPlanSelectOrRadio = true
                    }
                } else if (isGatewaySelect && options.isNotEmpty()) {
                    val bestGw = pickBestGatewayOption(options)
                        ?: options.firstOrNull { it.attrs.contains("selected", ignoreCase = true) }
                        ?: options.firstOrNull { it.value.isNotBlank() }
                    if (bestGw != null) {
                        fields += name to bestGw.value
                    }
                } else if (options.isNotEmpty()) {
                    val selectedOpt = options.firstOrNull { it.attrs.contains("selected", ignoreCase = true) }
                        ?: options.firstOrNull { it.value.isNotBlank() }
                    if (selectedOpt != null) {
                        fields += name to selectedOpt.value
                    }
                }
            }

            // 3. Match radio groups for plan/period and gateway
            for ((radioName, options) in radioGroups) {
                val lowerName = radioName.lowercase(Locale.US)
                val isGatewayRadio = looksLikeGatewayFieldName(lowerName) ||
                    options.any { opt ->
                        val l = (opt.value + " " + opt.label + " " + opt.attrs).lowercase(Locale.US)
                        l.contains("global track") || l.contains("paystation") ||
                            l.contains("sslcommerz") || l.contains("bkash")
                    }
                val isPlanRadio = looksLikePlanOrDurationFieldName(lowerName) ||
                    options.any { opt ->
                        val l = (opt.label + " " + opt.attrs).lowercase(Locale.US)
                        l.contains("month") || l.contains("year") || l.contains("annual") ||
                            l.contains("মাস") || l.contains("বছর")
                    }
                if (isPlanRadio && periodMonths != null && periodMonths > 0) {
                    val best = pickBestOptionForPeriod(options, periodMonths)
                    if (best != null) {
                        fields += radioName to best.value
                        matchedPlanField = true
                        if (lowerName.contains("plan")) hasExplicitPlanSelectOrRadio = true
                    }
                } else if (isGatewayRadio && options.isNotEmpty()) {
                    val bestGw = pickBestGatewayOption(options)
                        ?: options.firstOrNull { it.attrs.contains("checked", ignoreCase = true) }
                        ?: options.firstOrNull()
                    if (bestGw != null) {
                        fields += radioName to bestGw.value
                    }
                } else {
                    val checked = options.firstOrNull { it.attrs.contains("checked", ignoreCase = true) }
                        ?: options.firstOrNull()
                    if (checked != null) {
                        fields += radioName to checked.value
                    }
                }
            }

            // 4. Populate selected vehicle IDs
            if (vehicles.isNotEmpty()) {
                val preferredCheckboxName = deviceCheckboxNames.firstOrNull { it.endsWith("[]") }
                    ?: deviceCheckboxNames.firstOrNull()
                if (preferredCheckboxName != null) {
                    if (preferredCheckboxName.endsWith("[]") || vehicles.size == 1) {
                        vehicles.forEach { v -> fields += preferredCheckboxName to v.id.toString() }
                    } else {
                        fields += "device_ids" to vehicles.joinToString(",") { it.id.toString() }
                        vehicles.forEach { v -> fields += "${preferredCheckboxName}[]" to v.id.toString() }
                    }
                    matchedDeviceField = true
                }
                if (!matchedDeviceField) {
                    if (vehicles.size == 1) {
                        fields += "device_id" to vehicles.first().id.toString()
                    } else {
                        // Send devices[] + scalar device_ids (never mix device_ids with device_ids[] in PHP)
                        fields += "device_ids" to vehicles.joinToString(",") { it.id.toString() }
                        vehicles.forEach { v ->
                            fields += "devices[]" to v.id.toString()
                        }
                    }
                }
            }

            // 5. Populate requested billing period & discovered plan_id
            if (periodMonths != null && periodMonths > 0) {
                val isYear = periodMonths >= 12
                val yearsCount = (periodMonths / 12).coerceAtLeast(1).toString()
                if (!hasExplicitPlanSelectOrRadio) {
                    if (!serverPlanId.isNullOrBlank()) {
                        fields += "plan_id" to serverPlanId
                    } else {
                        deferredHiddenPlanFields.forEach { (k, v) ->
                            if (fields.none { it.first.equals(k, ignoreCase = true) }) {
                                fields += k to v
                            }
                        }
                    }
                }
                if (explicitMonthsFieldName != null) {
                    fields += explicitMonthsFieldName to periodMonths.toString()
                } else if (!matchedPlanField) {
                    fields += "months" to periodMonths.toString()
                }
                if (fields.none { it.first.equals("months", ignoreCase = true) }) {
                    fields += "months" to periodMonths.toString()
                }
                if (fields.none { it.first.equals("duration_months", ignoreCase = true) }) {
                    fields += "duration_months" to periodMonths.toString()
                }
                if (fields.none { it.first.equals("duration", ignoreCase = true) }) {
                    fields += "duration" to if (isYear) "year" else "month"
                }
                if (fields.none { it.first.equals("duration_type", ignoreCase = true) }) {
                    fields += "duration_type" to if (isYear) "years" else "months"
                }
                if (fields.none { it.first.equals("duration_value", ignoreCase = true) }) {
                    fields += "duration_value" to if (isYear) yearsCount else periodMonths.toString()
                }
                if (fields.none { it.first.equals("billing_cycle", ignoreCase = true) }) {
                    fields += "billing_cycle" to if (isYear) "yearly" else "monthly"
                }
                if (isYear) {
                    if (fields.none { it.first.equals("years", ignoreCase = true) }) {
                        fields += "years" to yearsCount
                    }
                    if (fields.none { it.first.equals("yearly", ignoreCase = true) }) {
                        fields += "yearly" to "1"
                    }
                }
            }

            val method = if (rawMethod.equals("POST", ignoreCase = true)) "POST" else "GET"
            candidates += score to BillingFormSubmission(
                actionUrl = resolvedAction,
                method = method,
                fields = fields,
                csrfToken = formCsrf
            )
        }

        return candidates.sortedByDescending { it.first }.map { it.second }
    }

    private data class RadioOption(
        val value: String,
        val attrs: String,
        val label: String
    )

    private fun pickBestOptionForPeriod(options: List<RadioOption>, periodMonths: Int): RadioOption? {
        if (options.isEmpty()) return null
        val wantYear = periodMonths >= 12
        var bestOpt: RadioOption? = null
        var bestScore = Int.MIN_VALUE

        for (opt in options) {
            val valLower = opt.value.trim().lowercase(Locale.US)
            val labelLower = opt.label.trim().lowercase(Locale.US)
            val attrsLower = opt.attrs.lowercase(Locale.US)
            val combined = "$valLower $labelLower $attrsLower"
            var s = 0

            val dataMonths = extractAttr(opt.attrs, "data-months")?.trim()?.toIntOrNull()
                ?: extractAttr(opt.attrs, "data-duration")?.trim()?.toIntOrNull()
                ?: extractAttr(opt.attrs, "data-period")?.trim()?.toIntOrNull()

            if (wantYear) {
                if (dataMonths == 12 || dataMonths == periodMonths) s += 140
                if (valLower in setOf("12", "year", "yearly", "annual", "1y", "1year", "1_year", "year_1", "12m", "12months", "12_months", "365")) s += 120
                if (combined.contains("12 month") || combined.contains("12 months") ||
                    combined.contains("1 year") || combined.contains("1year") ||
                    combined.contains("whole year") ||
                    combined.contains("yearly") || combined.contains("annual") ||
                    combined.contains("১২ মাস") || combined.contains("১২মাস") ||
                    combined.contains("১ বছর") || combined.contains("১বছর") ||
                    combined.contains("বার্ষিক") || combined.contains("বাৎসরিক") ||
                    combined.contains("20% off") || combined.contains("20%")
                ) {
                    s += 100
                } else if (Regex("""\b12\b""").containsMatchIn(combined)) {
                    s += 75
                }
                if (valLower == "1" || combined.contains("1 month") || combined.contains("monthly") || combined.contains("১ মাস") || combined.contains("মাসিক")) {
                    if (!combined.contains("12") && !combined.contains("year") && !combined.contains("বছর")) s -= 60
                }
            } else {
                if (dataMonths == periodMonths || dataMonths == 1) s += 140
                if (valLower in setOf("1", "month", "monthly", "1m", "1month", "1_month", "30")) s += 120
                if ((combined.contains("1 month") || combined.contains("1month") || combined.contains("monthly") ||
                        combined.contains("per month") || combined.contains("১ মাস") || combined.contains("১মাস") ||
                        combined.contains("মাসিক") || combined.contains("current bill")) &&
                    !combined.contains("12") && !combined.contains("year") && !combined.contains("বছর")
                ) {
                    s += 100
                }
                if (valLower in setOf("12", "year", "yearly", "annual", "1y", "1year", "365") ||
                    combined.contains("12 month") || combined.contains("year") ||
                    combined.contains("annual") || combined.contains("বছর") || combined.contains("১২ মাস") ||
                    combined.contains("বার্ষিক") || combined.contains("বাৎসরিক")
                ) {
                    s -= 80
                }
            }

            if (opt.value.isBlank() && s <= 0) s -= 20
            if (s > bestScore) {
                bestScore = s
                bestOpt = opt
            }
        }
        return if (bestScore > 0) bestOpt else null
    }

    private fun pickBestGatewayOption(options: List<RadioOption>): RadioOption? {
        if (options.isEmpty()) return null
        var best: RadioOption? = null
        var bestScore = 0
        for (opt in options) {
            val combined = "${opt.value} ${opt.label} ${opt.attrs}".lowercase(Locale.US)
            var s = 0
            if (combined.contains("global track security") || combined.contains("global_track_security") ||
                combined.contains("global-track-security") || combined.contains("globaltracksecurity")
            ) {
                s += 150
            } else if (combined.contains("global track") || combined.contains("global_scrutiny")) {
                s += 130
            } else if (combined.contains("paystation")) {
                s += 120
            } else if (combined.contains("bkash") || combined.contains("sslcommerz") || combined.contains("nagad")) {
                s += 90
            }
            if (opt.value.isNotBlank() && s > 0) s += 10
            if (s > bestScore) {
                bestScore = s
                best = opt
            }
        }
        return best
    }

    private fun looksLikeGatewayFieldName(lowerName: String): Boolean {
        return lowerName.contains("gateway") ||
            lowerName.contains("payment_method") ||
            lowerName.contains("pay_method") ||
            lowerName == "method" ||
            lowerName.contains("provider") ||
            lowerName.contains("channel")
    }

    private fun looksLikeDeviceFieldName(lowerName: String): Boolean {
        return lowerName.contains("device") ||
            lowerName.contains("vehicle") ||
            lowerName.contains("object") ||
            lowerName == "ids[]" ||
            lowerName == "ids" ||
            lowerName.contains("selected_device")
    }

    private fun looksLikePlanOrDurationFieldName(lowerName: String): Boolean {
        return lowerName.contains("plan") ||
            lowerName.contains("month") ||
            lowerName.contains("period") ||
            lowerName.contains("duration") ||
            lowerName.contains("cycle") ||
            lowerName.contains("package") ||
            lowerName.contains("tariff")
    }

    private fun extractAttr(attrs: String, attrName: String): String? {
        val dq = Regex("""\b${Regex.escape(attrName)}\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
            .find(attrs)?.groupValues?.getOrNull(1)
        if (dq != null) return dq
        val sq = Regex("""\b${Regex.escape(attrName)}\s*=\s*'([^']*)'""", RegexOption.IGNORE_CASE)
            .find(attrs)?.groupValues?.getOrNull(1)
        if (sq != null) return sq
        return Regex("""\b${Regex.escape(attrName)}\s*=\s*([^\s"'=<>`]+)""", RegexOption.IGNORE_CASE)
            .find(attrs)?.groupValues?.getOrNull(1)
    }

    private fun stripHtml(raw: String): String {
        return raw.replace(HTML_TAG_REGEX, " ")
            .replace("&nbsp;", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun resolveFormAction(rawAction: String, pageUrl: String, baseGatewayUrl: String): String? {
        if (rawAction.isBlank() || rawAction == "#") return pageUrl
        val lower = rawAction.lowercase(Locale.US)
        if (lower.startsWith("javascript:") || lower.startsWith("mailto:")) return null
        if (lower.startsWith("http://") || lower.startsWith("https://")) return rawAction
        val pageHttp = pageUrl.toHttpUrlOrNull() ?: baseGatewayUrl.toHttpUrlOrNull() ?: return null
        return pageHttp.resolve(rawAction)?.toString()
    }
}
