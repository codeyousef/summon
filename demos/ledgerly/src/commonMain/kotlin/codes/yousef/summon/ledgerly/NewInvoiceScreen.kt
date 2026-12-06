package codes.yousef.summon.ledgerly

import codes.yousef.summon.modifier.alignItems
import codes.yousef.summon.modifier.gridTemplateColumns
import codes.yousef.summon.modifier.marginTop
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.forms.AsyncValidator
import codes.yousef.summon.components.forms.FormController
import codes.yousef.summon.components.forms.FormFieldState
import codes.yousef.summon.components.forms.Validator
import codes.yousef.summon.components.input.TextField
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.modifier.event
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
private data class Exists(val exists: Boolean)

/** New-invoice form on FormController: touched errors, async uniqueness, dirty state, submit (video 4). */
class NewInvoiceScreen {
    private val blank = mapOf("customer" to "", "email" to "", "number" to "INV-1051", "amount" to "", "terms" to "Net 30", "notes" to "")
    private val form = FormController(blank).apply {
        register("customer", listOf(Validator.Required("Choose who this invoice is for")))
        register("email", listOf(Validator.Required("A billing email is required"), Validator.Email("That doesn't look like an email address")))
        register(
            "number",
            listOf(Validator.Required("Invoice number is required"), Validator.Pattern("^INV-\\d{4}$", "Use the format INV-0000")),
            asyncValidator = object : AsyncValidator {
                override suspend fun validate(value: String): String? {
                    val result = Api.get("/api/invoices/exists?number=$value", Exists.serializer())
                    return if (result.exists) "$value is already used by another invoice" else null
                }
            }
        )
        register("amount", listOf(Validator.Required("Enter an amount"), Validator.Custom { v ->
            val n = v.replace(",", "").toDoubleOrNull()
            if (n == null || n <= 0) "Amount must be a positive number" else null
        }))
        register("terms", emptyList())
        register("notes", emptyList())
    }
    private val checking = mutableStateOf(setOf<String>())
    private val verified = mutableStateOf(setOf<String>())

    private fun blur(name: String, async: Boolean) {
        form.field(name).onBlur()
        if (async && form.errors[name] == null) {
            checking.value = checking.value + name
            AppScope.launch {
                val error = form.validateFieldAsync(name)
                checking.value = checking.value - name
                verified.value = if (error == null) verified.value + name else verified.value - name
            }
        }
    }

    private fun submit() {
        AppScope.launch {
            val ok = form.submit { values ->
                val body = LedgerJson.encodeToString(kotlinx.serialization.json.JsonObject.serializer(),
                    kotlinx.serialization.json.JsonObject(values.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) }))
                val created = Api.post("/api/invoices", body, CreatedInvoice.serializer())
                Toasts.show("${created.id} created", "${created.customer} · ${money(created.amount, cents = true)}", millis = 4200)
            }
            if (ok) {
                verified.value = emptySet()
                form.reset(blank + ("number" to "INV-1052"))
            }
        }
    }

    @Composable
    fun Content() {
        AppShell("invoices") {
            PageHead("Invoices / New", "New invoice", "Draft an invoice and send it when you're ready.") {
                if (form.isDirty) Div("dirty") { Tag("i", "dirty-dot"); T("Unsaved changes") } else Div("saved") { Icon("check", "sm"); T("No changes") }
            }
            Div("grid", modifier = Modifier().gridTemplateColumns("1.35fr 1fr").alignItems("start")) {
                Div("card") {
                    Div("card-head") { Div("grow") { Div("card-title") { T("Invoice details") }; Div("card-sub") { T("Errors appear once you leave a field") } } }
                    Div("card-body") {
                        Div("form-grid") {
                            Field("customer", "Customer", placeholder = "e.g. Kestrel Robotics")
                            Field("email", "Billing email", placeholder = "billing@company.com")
                            Field("number", "Invoice number", async = true)
                            Field("amount", "Amount", placeholder = "0.00", prefix = "$")
                            TermsField()
                            Field("notes", "Notes", optional = true, placeholder = "Thanks for your business!", full = true)
                        }
                    }
                    Div("form-foot") {
                        val s = form.submission
                        if (s.submitCount > 0 && !form.isValid && !s.isSubmitting) Div("field-msg form-error") { Icon("alert", "sm"); T("Fix the highlighted fields to continue") }
                        Div("grow")
                        Btn("btn subtle", onClick = { verified.value = emptySet(); form.reset() }) { T("Discard") }
                        Btn(if (s.isSubmitting) "btn primary busy" else "btn primary", modifier = attr("data-submit", "true"), onClick = { submit() }) {
                            if (s.isSubmitting) { Spinner(); T("Creating invoice…") } else { Icon("send", "sm"); T("Create invoice") }
                        }
                    }
                }
                Preview()
            }
        }
    }

    @Composable
    private fun Field(name: String, label: String, placeholder: String = "", async: Boolean = false, optional: Boolean = false, prefix: String? = null, full: Boolean = false) {
        val field: FormFieldState = form.field(name)
        val isChecking = name in checking.value
        val ok = field.error == null && field.isTouched && (name in verified.value || (!async && field.value.isNotBlank()))
        val state = when {
            field.error != null -> " error"
            ok && !isChecking -> " ok"
            else -> ""
        }
        Div("field$state${if (full) " full" else ""}") {
            Tag("label", "field-label") { T(label); if (optional) T("Optional", "opt") }
            Div(if (prefix != null) "input-wrap has-prefix" else "input-wrap") {
                prefix?.let { T(it, "prefix") }
                TextField(
                    value = field.value,
                    onValueChange = { field.onValueChange(it); if (name in verified.value) verified.value = verified.value - name },
                    placeholder = placeholder,
                    modifier = Modifier().attribute("data-field", name).attribute("autocomplete", "off").event("blur") { blur(name, async) }
                )
            }
            Div("field-msg") {
                when {
                    isChecking -> { Spinner(); T("Checking availability…") }
                    field.error != null -> { Icon("alert", "sm"); T(field.error!!) }
                    ok && async -> { Icon("check-circle", "sm"); T("${field.value} is available") }
                    else -> {}
                }
            }
        }
    }

    @Composable
    private fun TermsField() {
        val terms = form.value("terms")
        Div("field") {
            Tag("label", "field-label") { T("Payment terms") }
            Div("chips") {
                listOf("Net 15", "Net 30", "Net 45").forEach { option ->
                    Div(if (terms == option) "chip on" else "chip", onClick = { form.setValue("terms", option) }) { T(option) }
                }
            }
            Div("field-msg")
        }
    }

    @Composable
    private fun Preview() {
        val v = form.values
        val amount = v["amount"].orEmpty().replace(",", "").toDoubleOrNull()
        Div("paper") {
            Div("paper-head") {
                Div("paper-brand") { Div("logo") { T("A") }; Div("user-text") { T("Acme Corp"); T("billing@acme.example", "who-sub") } }
                Div("paper-no") { Div("lbl") { T("Invoice") }; Div("val mono") { T(v["number"].orEmpty().ifBlank { "—" }) } }
            }
            Div("paper-meta") {
                Div { Div("lbl") { T("Bill to") }; Div("val") { T(v["customer"].orEmpty().ifBlank { "Customer name" }) }; T(v["email"].orEmpty(), "who-sub") }
                Div { Div("lbl") { T("Terms") }; Div("val") { T(v["terms"].orEmpty()) } }
            }
            Div("line") { T("Professional services"); T(amount?.let { money(it, cents = true) } ?: "$0.00", "num") }
            Div("line") { T("Tax (0%)"); T("$0.00", "num") }
            Div("line total") { T("Total due"); T(amount?.let { money(it, cents = true) } ?: "$0.00", "num") }
            v["notes"]?.takeIf { it.isNotBlank() }?.let { Div("sub", modifier = Modifier().marginTop("14px")) { T(it) } }
        }
    }
}
