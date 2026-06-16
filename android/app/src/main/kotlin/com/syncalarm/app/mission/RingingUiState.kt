package com.syncalarm.app.mission

/** 발령 화면 미션 진행 상태. */
sealed interface RingingUiState {
    data object Loading : RingingUiState

    data class Math(
        val missionIndex: Int,
        val missionTotal: Int,
        val problem: String,
        val solvedInMission: Int,
        val countInMission: Int,
        val lastWrong: Boolean,
    ) : RingingUiState

    data class Photo(
        val missionIndex: Int,
        val missionTotal: Int,
        val attemptsUsed: Int,
        val maxFail: Int,
    ) : RingingUiState

    data object Dismissed : RingingUiState
}
