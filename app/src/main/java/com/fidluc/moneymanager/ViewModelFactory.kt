package com.fidluc.moneymanager

object TimeSheetViewModelProvider {
    /*
    val Factory = viewModelFactory {
        // AppViewModel

        initializer {
            val app = timeSheetApp()
            AppViewModel(
                app.userPreferencesRepository,
                taskRepository = app.taskRepository
            )
        }
        // DashboardViewModel
        initializer {
            val app = timeSheetApp()
            DashboardViewModel(
                projectRepository = app.projectRepository,
                timesheetRepository = app.timesheetRepository,
                taskRepository = app.taskRepository,
                userPreferencesRepository = app.userPreferencesRepository
            )
        }

    }

     */
}

/**
 * Extension function to queries for [android.app.Application] object and returns an instance of
 * [].
 */
//fun CreationExtras.timeSheetApp(): TimeSheetApp =
//    (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as TimeSheetApp)
