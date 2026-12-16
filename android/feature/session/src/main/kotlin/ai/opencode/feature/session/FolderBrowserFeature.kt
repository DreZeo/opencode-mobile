package ai.opencode.feature.session

import ai.opencode.core.dependencies.dependency
import ai.opencode.core.strings.localized
import ai.opencode.core.store.Effect
import ai.opencode.core.store.Reduced
import ai.opencode.core.store.Reducer
import ai.opencode.core.store.cancellable
import ai.opencode.feature.session.sheet.asClientError
import ai.opencode.feature.session.sheet.clientResult
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.model.OpenCodeDirectoryListing

/**
 * Browsing the connected server's folders for a new session, from the Project sheet. Each folder is
 * read only when it's opened, one `GET /api/fs/list` through the server's default location, so
 * browsing never boots another location and never reads ahead.
 */
class FolderBrowserFeature : Reducer<FolderBrowserFeature.State, FolderBrowserFeature.Action> {
    /** A folder pushed in the Project sheet; null is where browsing starts, the server's default folder. */
    data class Route(val path: String?)

    sealed interface Listing {
        data object Loading : Listing
        data class Loaded(val listing: OpenCodeDirectoryListing) : Listing
        data class Failed(val message: String) : Listing
    }

    enum class Management { Unknown, Supported, Unsupported }

    sealed interface FolderDialog {
        data class Create(val parent: String, val draft: String = "", val error: String? = null) : FolderDialog
        data class Rename(val path: String, val draft: String, val error: String? = null) : FolderDialog
        data class Delete(val path: String, val error: String? = null) : FolderDialog
    }

    sealed interface NameResult {
        data class Valid(val name: String) : NameResult
        data class Invalid(val message: String) : NameResult
    }

    data class State(
        val server: OpenCodeServer,
        /** The Project sheet's navigation path. */
        val routes: List<Route> = emptyList(),
        val listings: Map<Route, Listing> = emptyMap(),
        val management: Management = Management.Unknown,
        val dialog: FolderDialog? = null,
        val busy: Boolean = false,
    ) {
        /** A route's absolute path, once known. */
        fun directory(route: Route): String? {
            route.path?.let { return it }
            return (listings[route] as? Listing.Loaded)?.listing?.directory
        }

        /** The folder can be chosen once the server has listed it. */
        fun canSelect(route: Route): Boolean = listings[route] is Listing.Loaded
    }

    sealed interface Action {
        /** The Project sheet's navigation path, from its stack. */
        data class RoutesChanged(val routes: List<Route>) : Action
        data class FolderAppeared(val route: Route) : Action
        data class RetryTapped(val route: Route) : Action
        data class Listed(val route: Route, val result: Result<OpenCodeDirectoryListing>) : Action
        /** A folder above the current one, from the title menu. */
        data class AncestorTapped(val path: String) : Action
        data class SelectTapped(val route: Route) : Action
        data object CapabilityCheckRequested : Action
        data class ManagementResolved(val supported: Boolean) : Action
        data object NewFolderTapped : Action
        data class RenameTapped(val path: String) : Action
        data class DeleteTapped(val path: String) : Action
        data class DialogDraftChanged(val draft: String) : Action
        data object DialogSubmitted : Action
        data object DialogDismissed : Action
        data class Created(val route: Route, val result: Result<String>) : Action
        data class Renamed(val route: Route, val oldPath: String, val name: String, val result: Result<String>) : Action
        data class Deleted(val route: Route, val path: String, val result: Result<Unit>) : Action
        data class Delegate(val delegate: FolderBrowserFeature.Delegate) : Action
    }

    sealed interface Delegate {
        data class Selected(val directory: String) : Delegate
    }

    override fun reduce(state: State, action: Action): Reduced<State, Action> = when (action) {
        is Action.Delegate -> Reduced(state)
        is Action.RoutesChanged -> Reduced(state.copy(routes = action.routes))
        // Coming back to a folder shows what it showed; a failure waits for Try Again.
        is Action.FolderAppeared -> if (state.listings[action.route] != null) Reduced(state) else load(action.route, state)
        is Action.RetryTapped -> load(action.route, state)
        is Action.Listed -> action.result.fold(
            onSuccess = { Reduced(state.copy(listings = state.listings + (action.route to Listing.Loaded(it)))) },
            onFailure = { Reduced(state.copy(listings = state.listings + (action.route to Listing.Failed(it.asClientError().message)))) },
        )
        is Action.AncestorTapped -> {
            val index = state.routes.indexOfLast { state.directory(it) == action.path }
            if (index >= 0) {
                Reduced(state.copy(routes = state.routes.take(index + 1)))
            } else {
                // Above where browsing started: it replaces the stack, and loads.
                val route = Route(action.path)
                val next = state.copy(routes = listOf(route))
                if (next.listings[route] == null) load(route, next) else Reduced(next)
            }
        }
        is Action.SelectTapped -> {
            val directory = state.directory(action.route)
            if (!state.canSelect(action.route) || directory == null) {
                Reduced(state)
            } else {
                Reduced(state, Effect.send(Action.Delegate(Delegate.Selected(directory))))
            }
        }
        is Action.CapabilityCheckRequested -> checkCapability(state)
        is Action.ManagementResolved -> if (state.management == Management.Unknown) {
            Reduced(state.copy(management = if (action.supported) Management.Supported else Management.Unsupported))
        } else {
            Reduced(state)
        }
        is Action.NewFolderTapped -> {
            val route = state.routes.lastOrNull()
            val directory = route?.let(state::directory)
            if (state.management != Management.Supported || state.busy || state.dialog != null || directory == null) {
                Reduced(state)
            } else {
                Reduced(state.copy(dialog = FolderDialog.Create(parent = directory)))
            }
        }
        is Action.RenameTapped -> {
            if (state.management != Management.Supported || state.busy || state.dialog != null) Reduced(state)
            else Reduced(state.copy(dialog = FolderDialog.Rename(path = action.path, draft = name(action.path))))
        }
        is Action.DeleteTapped -> {
            if (state.management != Management.Supported || state.busy || state.dialog != null) Reduced(state)
            else Reduced(state.copy(dialog = FolderDialog.Delete(path = action.path)))
        }
        is Action.DialogDraftChanged -> {
            val dialog = state.dialog
            if (state.busy || dialog == null) Reduced(state)
            else when (dialog) {
                is FolderDialog.Create -> Reduced(state.copy(dialog = dialog.copy(draft = action.draft, error = null)))
                is FolderDialog.Rename -> Reduced(state.copy(dialog = dialog.copy(draft = action.draft, error = null)))
                is FolderDialog.Delete -> Reduced(state)
            }
        }
        is Action.DialogSubmitted -> submit(state)
        is Action.DialogDismissed -> if (state.busy) Reduced(state) else Reduced(state.copy(dialog = null))
        is Action.Created -> action.result.fold(
            onSuccess = { path ->
                val next = state.invalidateUnder(path)
                val route = state.routes.lastOrNull()
                if (route != action.route) Reduced(next) else refreshAfterSuccess(next, action.route)
            },
            onFailure = { failOperation(state, action.route, it.asClientError(), Operation.Create) },
        )
        is Action.Renamed -> action.result.fold(
            onSuccess = { newPath ->
                val next = state.invalidateUnder(action.oldPath).invalidateUnder(newPath)
                val route = state.routes.lastOrNull()
                if (route != action.route) Reduced(next) else refreshAfterSuccess(next, action.route)
            },
            onFailure = { failOperation(state, action.route, it.asClientError(), Operation.Rename) },
        )
        is Action.Deleted -> action.result.fold(
            onSuccess = {
                val next = state.invalidateUnder(action.path)
                val route = state.routes.lastOrNull()
                if (route != action.route) Reduced(next) else refreshAfterSuccess(next, action.route)
            },
            onFailure = { failOperation(state, action.route, it.asClientError(), Operation.Delete) },
        )
    }

    private fun checkCapability(state: State): Reduced<State, Action> {
        if (state.management != Management.Unknown) return Reduced(state)
        val client = dependency(OpenCodeClient)
        val server = state.server
        return Reduced(
            state,
            Effect.run<Action> { send ->
                val supported = clientResult { client.folderManagementSupported(server) }.getOrDefault(false)
                send(Action.ManagementResolved(supported))
            }.cancellable(CancelID.CapabilityCheck, cancelInFlight = true),
        )
    }

    private fun submit(state: State): Reduced<State, Action> {
        val dialog = state.dialog
        if (state.busy || dialog == null) return Reduced(state)
        val route = state.routes.lastOrNull() ?: return Reduced(state)
        val client = dependency(OpenCodeClient)
        val server = state.server
        return when (dialog) {
            is FolderDialog.Create -> when (val result = validateName(dialog.draft)) {
                is NameResult.Invalid -> Reduced(state.copy(dialog = dialog.copy(error = result.message)))
                is NameResult.Valid -> Reduced(
                    state.copy(busy = true, dialog = dialog.copy(error = null)),
                    Effect.run<Action> { send ->
                        send(Action.Created(route, clientResult { client.createFolder(server, dialog.parent, result.name) }))
                    }.cancellable(CancelID.Mutation, cancelInFlight = true),
                )
            }
            is FolderDialog.Rename -> when (val result = validateName(dialog.draft)) {
                is NameResult.Invalid -> Reduced(state.copy(dialog = dialog.copy(error = result.message)))
                is NameResult.Valid -> {
                    if (result.name == name(dialog.path)) {
                        Reduced(state.copy(dialog = dialog.copy(error = null)))
                    } else {
                        Reduced(
                            state.copy(busy = true, dialog = dialog.copy(error = null)),
                            Effect.run<Action> { send ->
                                send(Action.Renamed(route, dialog.path, result.name, clientResult { client.renameFolder(server, dialog.path, result.name) }))
                            }.cancellable(CancelID.Mutation, cancelInFlight = true),
                        )
                    }
                }
            }
            is FolderDialog.Delete -> Reduced(
                state.copy(busy = true, dialog = dialog.copy(error = null)),
                Effect.run<Action> { send ->
                    send(Action.Deleted(route, dialog.path, clientResult { client.deleteFolder(server, dialog.path) }))
                }.cancellable(CancelID.Mutation, cancelInFlight = true),
            )
        }
    }

    private fun refreshAfterSuccess(state: State, route: Route): Reduced<State, Action> =
        load(route, state.copy(busy = false, dialog = null))

    private fun failOperation(state: State, route: Route, error: OpenCodeClientError, operation: Operation): Reduced<State, Action> {
        if (state.routes.lastOrNull() != route) return Reduced(state)
        val management = if (error.isUnsupported) Management.Unsupported else state.management
        val dialog = state.dialog?.withError(folderError(error, operation))
        return Reduced(state.copy(busy = false, management = management, dialog = dialog))
    }

    private fun State.invalidateUnder(path: String): State {
        val removed = listings.keys.filter { route ->
            val directory = directory(route)
            directory != null && isSameOrDescendant(directory, path)
        }
        if (removed.isEmpty()) return this
        return copy(listings = listings - removed.toSet())
    }

    private fun load(route: Route, state: State): Reduced<State, Action> {
        val client = dependency(OpenCodeClient)
        val server = state.server
        return Reduced(
            state.copy(listings = state.listings + (route to Listing.Loading)),
            Effect.run<Action> { send ->
                send(Action.Listed(route, clientResult { client.listDirectory(server, route.path) }))
            }.cancellable(LoadID(route), cancelInFlight = true),
        )
    }

    private data class LoadID(val route: Route)

    private object CancelID {
        const val CapabilityCheck = "FolderBrowser.capability"
        const val Mutation = "FolderBrowser.mutation"
    }

    companion object {
        /** The folders above [path], nearest last, for the title menu. */
        fun ancestors(path: String): List<String> {
            val result = mutableListOf<String>()
            var current = deletingLastPathComponent(path)
            while (current.isNotEmpty() && current != path && current !in result) {
                result.add(0, current)
                if (current == "/") break
                current = deletingLastPathComponent(current)
            }
            return result
        }

        fun name(path: String): String {
            val name = lastPathComponent(path)
            return name.ifEmpty { path }
        }

        /** `NSString.lastPathComponent`: trailing slashes ignored; "/" stays "/". */
        private fun lastPathComponent(path: String): String {
            if (path.isEmpty()) return ""
            val trimmed = path.trimEnd('/')
            if (trimmed.isEmpty()) return "/"
            return trimmed.substringAfterLast('/')
        }

        /** `NSString.deletingLastPathComponent`: "/a/b" → "/a", "/a" → "/", "a" → "", "/" → "/". */
        private fun deletingLastPathComponent(path: String): String {
            if (path.isEmpty()) return ""
            val trimmed = path.trimEnd('/')
            if (trimmed.isEmpty()) return "/"
            val slash = trimmed.lastIndexOf('/')
            return when {
                slash < 0 -> ""
                slash == 0 -> "/"
                else -> trimmed.substring(0, slash).trimEnd('/').ifEmpty { "/" }
            }
        }

        internal fun validateName(input: String): NameResult {
            val name = input.trim()
            return when {
                name.isEmpty() -> NameResult.Invalid(localized(R.string.session_folder_name_required))
                name == "." || name == ".." || name.any { it == '/' || it == '\\' || it == '\u0000' } ->
                    NameResult.Invalid(localized(R.string.session_folder_name_invalid))
                else -> NameResult.Valid(name)
            }
        }
    }
}

private fun FolderBrowserFeature.FolderDialog.withError(message: String): FolderBrowserFeature.FolderDialog = when (this) {
    is FolderBrowserFeature.FolderDialog.Create -> copy(error = message)
    is FolderBrowserFeature.FolderDialog.Rename -> copy(error = message)
    is FolderBrowserFeature.FolderDialog.Delete -> copy(error = message)
}

private fun folderError(error: OpenCodeClientError, operation: Operation): String = when {
    error.isUnsupported -> localized(R.string.session_folder_management_unsupported)
    error.statusCode == 409 -> localized(R.string.session_folder_name_conflict)
    error.statusCode == 400 && operation != Operation.Delete -> localized(R.string.session_folder_name_invalid)
    else -> localized(
        when (operation) {
            Operation.Create -> R.string.session_folder_create_failed
            Operation.Rename -> R.string.session_folder_rename_failed
            Operation.Delete -> R.string.session_folder_delete_failed
        },
    )
}

private enum class Operation { Create, Rename, Delete }

private fun isSameOrDescendant(path: String, ancestor: String): Boolean {
    val p = path.trimEnd('/')
    val a = ancestor.trimEnd('/')
    if (p == a) return true
    return if (a.isEmpty()) p.startsWith("/") else p.startsWith("$a/")
}
