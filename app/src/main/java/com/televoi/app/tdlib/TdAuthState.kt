package com.televoi.app.tdlib

sealed interface TdAuthState {
    data object Idle : TdAuthState
    data object Connecting : TdAuthState
    data object WaitingCredentials : TdAuthState
    data object WaitingPhoneNumber : TdAuthState
    data class WaitingCode(val codeHint: String? = null) : TdAuthState
    data class WaitingPassword(val passwordHint: String? = null) : TdAuthState
    data object Ready : TdAuthState
    data object LoggingOut : TdAuthState
    data class Error(val message: String) : TdAuthState
}
