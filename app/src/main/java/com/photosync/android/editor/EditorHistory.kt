package com.photosync.android.editor

/**
 * Bounded immutable undo/redo stack for non-destructive photo edit states.
 */
class EditorHistory(
    initialState: PhotoEditState = PhotoEditState(),
    private val maxDepth: Int = DEFAULT_MAX_DEPTH,
) {
    private val undoStack = ArrayDeque<PhotoEditState>()
    private val redoStack = ArrayDeque<PhotoEditState>()

    var current: PhotoEditState = initialState
        private set

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun commit(nextState: PhotoEditState): PhotoEditState {
        if (nextState == current) return current
        undoStack.addLast(current)
        while (undoStack.size > maxDepth) {
            undoStack.removeFirst()
        }
        redoStack.clear()
        current = nextState
        return current
    }

    fun undo(): PhotoEditState {
        if (undoStack.isEmpty()) return current
        redoStack.addLast(current)
        current = undoStack.removeLast()
        return current
    }

    fun redo(): PhotoEditState {
        if (redoStack.isEmpty()) return current
        undoStack.addLast(current)
        current = redoStack.removeLast()
        return current
    }

    fun reset(): PhotoEditState {
        undoStack.clear()
        redoStack.clear()
        current = PhotoEditState()
        return current
    }

    companion object {
        const val DEFAULT_MAX_DEPTH = 40
    }
}
