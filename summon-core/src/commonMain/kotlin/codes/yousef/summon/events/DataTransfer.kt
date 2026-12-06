package codes.yousef.summon.events

/**
 * Holds the data that is being dragged during a drag and drop operation.
 */
class DataTransfer {
    private val data = mutableMapOf<String, String>()
    // Browser renderers copy the native DataTransfer in before a typed handler runs and, for
    // dragstart, copy it back out afterwards.
    
    /**
     * Sets the data for the given format.
     */
    fun setData(format: String, value: String) {
        data[format] = value
    }
    
    /**
     * Retrieves the data for the given format.
     */
    fun getData(format: String): String {
        return data[format] ?: ""
    }
    
    /** Formats that currently hold data. */
    val types: Set<String> get() = data.keys.toSet()

    /**
     * Removes the data associated with the given format.
     */
    fun clearData(format: String? = null) {
        if (format != null) {
            data.remove(format)
        } else {
            data.clear()
        }
    }
}
