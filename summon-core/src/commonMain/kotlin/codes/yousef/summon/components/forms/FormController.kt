package codes.yousef.summon.components.forms

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.state.MutableState
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CancellationException

/**
 * Submission lifecycle of a [FormController].
 *
 * @property isSubmitting True while the submit handler runs.
 * @property submitCount Number of submit attempts, including ones blocked by validation.
 * @property error Failure thrown by the last submit handler, cleared by the next attempt.
 */
data class FormSubmission(
    val isSubmitting: Boolean = false,
    val submitCount: Int = 0,
    val error: Throwable? = null
)

/**
 * Hoisted state of one field, shaped for direct use by input components:
 * `TextField(value = field.value, onValueChange = field.onValueChange, ...)`.
 *
 * @property name Field name.
 * @property value Current value.
 * @property error Validation error to display; only reported once the field is touched.
 * @property isTouched True once the user has left the field or a submit was attempted.
 * @property isDirty True when the value differs from its initial value.
 * @property onValueChange Updates the value (and revalidates if the field is touched).
 * @property onBlur Marks the field touched and validates it.
 */
data class FormFieldState(
    val name: String,
    val value: String,
    val error: String?,
    val isTouched: Boolean,
    val isDirty: Boolean,
    val onValueChange: (String) -> Unit,
    val onBlur: () -> Unit
)

/**
 * Tracks the values, touched/dirty flags, validation errors, and submission of a form.
 *
 * Validation rules and async-staleness handling are delegated to [FormValidationState];
 * this class owns only the form's interaction state. All state is observable, so composables
 * reading it recompose when it changes.
 *
 * @param initialValues Initial value per field name.
 */
class FormController(initialValues: Map<String, String> = emptyMap()) {
    private var initial: Map<String, String> = initialValues
    private val validation = FormValidationState()
    private val valuesState: MutableState<Map<String, String>> = mutableStateOf(initialValues)
    private val touchedState: MutableState<Set<String>> = mutableStateOf(emptySet())
    private val errorsState: MutableState<Map<String, String?>> = mutableStateOf(emptyMap())
    private val submissionState: MutableState<FormSubmission> = mutableStateOf(FormSubmission())
    private val registered = mutableSetOf<String>()

    /** Current values by field name. */
    val values: Map<String, String> get() = valuesState.value

    /** Current validation errors by field name (null means valid). */
    val errors: Map<String, String?> get() = errorsState.value

    /** Submission lifecycle. */
    val submission: FormSubmission get() = submissionState.value

    /** True when any field differs from its initial value. */
    val isDirty: Boolean get() = fieldNames().any(::isDirty)

    /** True when no field currently has a validation error. */
    val isValid: Boolean get() = errors.values.all { it == null }

    /**
     * Declares a field and its validation rules. Registering again replaces the rules.
     */
    fun register(
        name: String,
        validators: List<Validator> = emptyList(),
        asyncValidator: AsyncValidator? = null
    ) {
        registered += name
        validation.registerField(name, validators)
        if (asyncValidator != null) validation.registerAsyncValidator(name, asyncValidator)
        if (name !in valuesState.value) valuesState.value = valuesState.value + (name to (initial[name] ?: ""))
    }

    /** Current value of [name]. */
    fun value(name: String): String = values[name] ?: ""

    /** True once [name] has been blurred or a submit was attempted. */
    fun isTouched(name: String): Boolean = name in touchedState.value

    /** True when [name] differs from its initial value. */
    fun isDirty(name: String): Boolean = value(name) != (initial[name] ?: "")

    /** Sets the value of [name]; a touched field is revalidated immediately. */
    fun setValue(name: String, value: String) {
        valuesState.value = values + (name to value)
        if (isTouched(name)) validateField(name)
    }

    /** Marks [name] touched (typically on blur) and validates it synchronously. */
    fun markTouched(name: String) {
        touchedState.value = touchedState.value + name
        validateField(name)
    }

    /** Runs synchronous rules for [name] and records the result. */
    fun validateField(name: String): String? {
        val error = validation.validateField(name, value(name))
        recordError(name, error)
        return error
    }

    /**
     * Runs synchronous then asynchronous rules for [name]. Returns null without recording when
     * a newer validation of the same field superseded this one.
     */
    suspend fun validateFieldAsync(name: String): String? {
        val error = validation.validateFieldAsync(name, value(name))
        if (validation.getError(name) == error) recordError(name, error)
        return error
    }

    /** Hoisted state of [name] for an input component. */
    fun field(name: String): FormFieldState = FormFieldState(
        name = name,
        value = value(name),
        error = if (isTouched(name)) errors[name] else null,
        isTouched = isTouched(name),
        isDirty = isDirty(name),
        onValueChange = { setValue(name, it) },
        onBlur = { markTouched(name) }
    )

    /**
     * Marks every field touched, validates all of them (including async rules), and runs
     * [onSubmit] with the values only if the form is valid. Concurrent submits are ignored.
     *
     * @return True when [onSubmit] completed successfully.
     */
    suspend fun submit(onSubmit: suspend (Map<String, String>) -> Unit): Boolean {
        if (submission.isSubmitting) return false
        submissionState.value = FormSubmission(isSubmitting = true, submitCount = submission.submitCount + 1)
        try {
            touchedState.value = touchedState.value + fieldNames()
            fieldNames().forEach { validateFieldAsync(it) }
            if (!isValid) {
                submissionState.value = submission.copy(isSubmitting = false)
                return false
            }
            onSubmit(values)
            submissionState.value = submission.copy(isSubmitting = false)
            return true
        } catch (error: CancellationException) {
            submissionState.value = submission.copy(isSubmitting = false)
            throw error
        } catch (error: Throwable) {
            submissionState.value = submission.copy(isSubmitting = false, error = error)
            return false
        }
    }

    /**
     * Restores the form to [values] (the current initial values by default) and clears touched
     * state, errors, and submission state. The restored values become the new baseline for dirty tracking.
     */
    fun reset(values: Map<String, String> = initial) {
        initial = values
        valuesState.value = registered.associateWith { values[it] ?: "" } + values
        touchedState.value = emptySet()
        validation.clearAllErrors()
        errorsState.value = emptyMap()
        submissionState.value = FormSubmission()
    }

    private fun fieldNames(): Set<String> = registered + values.keys

    private fun recordError(name: String, error: String?) {
        errorsState.value = errors + (name to error)
    }
}

/** Remembers a [FormController] for the current composition. */
@Composable
fun rememberFormController(initialValues: Map<String, String> = emptyMap()): FormController =
    remember { FormController(initialValues) }
