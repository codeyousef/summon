package codes.yousef.summon.components.forms

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FormControllerTest {
    private fun invoiceForm() = FormController(mapOf("customer" to "Acme Corp", "amount" to "")).apply {
        register("customer", listOf(Validator.Required("Customer is required")))
        register("amount", listOf(Validator.Required("Amount is required")))
    }

    @Test
    fun tracksDirtyAgainstInitialValues() {
        val form = invoiceForm()
        assertFalse(form.isDirty)
        form.setValue("amount", "500")
        assertTrue(form.isDirty("amount"))
        assertTrue(form.isDirty)
        form.setValue("amount", "")
        assertFalse(form.isDirty)
    }

    @Test
    fun errorsAreHiddenUntilTheFieldIsTouched() {
        val form = invoiceForm()
        form.setValue("customer", "")
        assertNull(form.field("customer").error, "untouched fields do not show errors")
        form.field("customer").onBlur()
        assertTrue(form.isTouched("customer"))
        assertEquals("Customer is required", form.field("customer").error)
        form.field("customer").onValueChange("Globex")
        assertNull(form.field("customer").error, "touched fields revalidate on change")
    }

    @Test
    fun submitTouchesAllFieldsAndBlocksInvalidForms() = runTest {
        val form = invoiceForm()
        var submitted: Map<String, String>? = null
        assertFalse(form.submit { submitted = it })
        assertNull(submitted)
        assertTrue(form.isTouched("amount"))
        assertEquals("Amount is required", form.field("amount").error)
        assertEquals(1, form.submission.submitCount)
        assertFalse(form.submission.isSubmitting)
    }

    @Test
    fun submitRunsHandlerWithValuesAndTracksLoading() = runTest {
        val form = invoiceForm()
        form.setValue("amount", "750")
        val gate = CompletableDeferred<Unit>()
        var submitted: Map<String, String>? = null
        val result = async { form.submit { submitted = it; gate.await() } }
        runCurrent()
        assertTrue(form.submission.isSubmitting)
        assertFalse(form.submit { error("a concurrent submit must be ignored") })
        gate.complete(Unit)
        assertTrue(result.await())
        assertEquals("750", submitted?.get("amount"))
        assertFalse(form.submission.isSubmitting)
    }

    @Test
    fun submitHandlerFailureIsCapturedAndClearedOnRetry() = runTest {
        val form = invoiceForm()
        form.setValue("amount", "10")
        assertFalse(form.submit { error("server rejected") })
        assertEquals("server rejected", form.submission.error?.message)
        assertTrue(form.submit { })
        assertNull(form.submission.error)
        assertEquals(2, form.submission.submitCount)
    }

    @Test
    fun asyncValidatorsRunOnSubmit() = runTest {
        val form = FormController()
        form.register("invoiceNumber", asyncValidator = object : AsyncValidator {
            override suspend fun validate(value: String): String? = if (value == "INV-1") "Already exists" else null
        })
        form.setValue("invoiceNumber", "INV-1")
        assertFalse(form.submit { })
        assertEquals("Already exists", form.field("invoiceNumber").error)
        form.setValue("invoiceNumber", "INV-2")
        assertTrue(form.submit { })
    }

    @Test
    fun resetRestoresBaselineAndClearsInteractionState() = runTest {
        val form = invoiceForm()
        form.setValue("amount", "")
        form.submit { }
        form.reset(mapOf("customer" to "Initech", "amount" to "99"))
        assertEquals("Initech", form.value("customer"))
        assertFalse(form.isDirty)
        assertFalse(form.isTouched("amount"))
        assertTrue(form.isValid)
        assertEquals(FormSubmission(), form.submission)
    }
}
