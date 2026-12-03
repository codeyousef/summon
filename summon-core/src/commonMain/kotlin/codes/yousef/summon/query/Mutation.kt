package codes.yousef.summon.query

import codes.yousef.summon.state.MutableState
import codes.yousef.summon.state.State
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Lifecycle of a mutation. */
enum class MutationStatus { IDLE, PENDING, SUCCESS, ERROR }

/**
 * Immutable snapshot of a mutation.
 *
 * @property status Current lifecycle stage.
 * @property result Result of the last successful run.
 * @property error Failure of the last run.
 */
data class MutationState<out R>(
    val status: MutationStatus = MutationStatus.IDLE,
    val result: R? = null,
    val error: Throwable? = null
) {
    /** True while a run is in progress. */
    val isPending: Boolean get() = status == MutationStatus.PENDING
}

/**
 * A side effect (POST/PUT/DELETE, …) with observable state. Create it with
 * [QueryClient.mutation] so successful runs can invalidate related queries.
 */
class Mutation<V, R> internal constructor(
    private val scope: CoroutineScope,
    private val perform: suspend (V) -> R,
    private val onOutcome: (Outcome<V, R>) -> Unit
) {
    internal sealed interface Outcome<V, R> {
        data class Success<V, R>(val variables: V, val result: R) : Outcome<V, R>
        data class Failure<V, R>(val variables: V, val error: Throwable) : Outcome<V, R>
    }

    private val mutableState: MutableState<MutationState<R>> = mutableStateOf(MutationState())

    /** Observable mutation state. */
    val state: State<MutationState<R>> get() = mutableState

    /** Runs the mutation and returns its result, throwing its failure. */
    suspend fun mutateAsync(variables: V): R {
        mutableState.value = MutationState(MutationStatus.PENDING, result = mutableState.value.result)
        return try {
            val result = perform(variables)
            mutableState.value = MutationState(MutationStatus.SUCCESS, result = result)
            onOutcome(Outcome.Success(variables, result))
            result
        } catch (error: CancellationException) {
            mutableState.value = MutationState()
            throw error
        } catch (error: Throwable) {
            mutableState.value = MutationState(MutationStatus.ERROR, error = error)
            onOutcome(Outcome.Failure(variables, error))
            throw error
        }
    }

    /** Runs the mutation in the client's scope; observe [state] for the outcome. */
    fun mutate(variables: V): Job = scope.launch { runCatching { mutateAsync(variables) } }

    /** Returns the state to idle. */
    fun reset() {
        mutableState.value = MutationState()
    }
}
