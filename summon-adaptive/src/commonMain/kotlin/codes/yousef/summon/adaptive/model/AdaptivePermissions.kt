package codes.yousef.summon.adaptive.model

import codes.yousef.summon.security.Principal

/**
 * The permissions the current user holds. This is the single permission check used for slot
 * filtering, macro validation, and stripping the catalog sent to compilers.
 *
 * @property granted Permission names.
 */
class AdaptivePermissions(val granted: Set<String>) {
    /** Permissions [descriptor] requires that the user lacks. */
    fun missingFor(descriptor: ActionDescriptor): Set<String> = descriptor.requiredPermissions - granted

    /** True if the user may see and run [descriptor]. */
    fun allows(descriptor: ActionDescriptor): Boolean = missingFor(descriptor).isEmpty()

    /** The subset of [descriptors] the user may run. */
    fun permitted(descriptors: List<ActionDescriptor>): List<ActionDescriptor> = descriptors.filter(::allows)

    /** Common permission sets. */
    companion object {
        /** A user with no permissions (still allowed actions that require none). */
        val None: AdaptivePermissions = AdaptivePermissions(emptySet())

        /** Permissions held by a Summon security [principal]. */
        fun of(principal: Principal): AdaptivePermissions =
            AdaptivePermissions(principal.permissions.map { it.name }.toSet())
    }
}
