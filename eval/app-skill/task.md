Build a small "Tasks" single-page app in this project with the Summon UI framework (already a dependency, `codes.yousef:summon:0.9.1.0`). The browser entry point is `src/jsMain/kotlin/Main.kt`; `src/commonMain/kotlin/TaskApi.kt` is a fake backend you must use and must not change.

Requirements (the `data-testid` attributes are how the app will be tested, so use them exactly):

1. On load, call `TaskApi.load()`. While it is loading, show an element with `data-testid="loading"`. Then list the tasks.
2. Each task is a row with `data-testid="task"` containing:
   - the title in an element with `data-testid="task-title"`; clicking it navigates to `/tasks/<id>` without a full page reload;
   - a checkbox `data-testid="toggle"` (an `<input type="checkbox">`) that marks the task done or not done;
   - a button `data-testid="expand"` that shows or hides that task's notes in an element `data-testid="notes"`. Whether a row is expanded is that row's own UI state;
   - a button `data-testid="delete"` that removes the task.
3. An `<input>` with `data-testid="new-title"` and a button `data-testid="add"` add a new task (not done, empty notes) at the end of the list and clear the input. If the title is blank, don't add anything and show `Title is required` in an element with `data-testid="title-error"`; hide the error after a successful add.
4. An element `data-testid="remaining"` shows `<n> left`, where n is the number of tasks not done.
5. Filters: links or buttons `data-testid="filter-all"`, `filter-open` and `filter-done` navigate to `/`, `/?filter=open` and `/?filter=done`, and the list shows only matching tasks. Loading `/?filter=done` directly must also work.
6. `/tasks/<id>` shows that task's title in `data-testid="detail-title"` and its notes, with a link back to `/`. Loading `/tasks/t2` directly must work.

Tasks only need to live in memory for the session. Styling is up to you; keep it tidy.

When you're done, `./gradlew jsBrowserDevelopmentWebpack` must succeed. The app is served from `build/kotlin-webpack/js/developmentExecutable/` plus `src/jsMain/resources/index.html`, with every path falling back to `index.html`.
