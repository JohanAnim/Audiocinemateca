package com.johang.audiocinemateca.presentation.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.johang.audiocinemateca.domain.model.LoginResult
import com.johang.audiocinemateca.data.AuthCatalogRepository
import com.johang.audiocinemateca.domain.usecase.LoadCatalogUseCase
import com.johang.audiocinemateca.domain.usecase.LoginUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

import com.johang.audiocinemateca.R
import com.johang.audiocinemateca.media.SoundEffectsPlayer
import com.johang.audiocinemateca.media.VoicePlayer
import kotlinx.coroutines.delay

sealed class LoginErrorEvent {
    object InvalidCredentials : LoginErrorEvent()
    object Forbidden : LoginErrorEvent()
    object ServerError : LoginErrorEvent()
    object MissingUsername : LoginErrorEvent()
    object MissingPassword : LoginErrorEvent()
    data class Unknown(val message: String) : LoginErrorEvent()
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val loginUseCase: LoginUseCase,
    private val loadCatalogUseCase: LoadCatalogUseCase,
    private val soundEffectsPlayer: SoundEffectsPlayer,
    private val voicePlayer: VoicePlayer
) : ViewModel() {

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _banMessage = MutableStateFlow<String?>(null)
    val banMessage: StateFlow<String?> = _banMessage

    private val _loginSuccess = MutableStateFlow<Boolean>(false)
    val loginSuccess: StateFlow<Boolean> = _loginSuccess

    private val _catalogDownloadState = MutableStateFlow<AuthCatalogRepository.LoadCatalogResultWithProgress?>(null)
    val catalogDownloadState: StateFlow<AuthCatalogRepository.LoadCatalogResultWithProgress?> = _catalogDownloadState

    private val _isUserLoggedIn = MutableStateFlow<Boolean>(false)
    val isUserLoggedIn: StateFlow<Boolean> = _isUserLoggedIn

    private val _isLoggingIn = MutableStateFlow<Boolean>(false)
    val isLoggingIn: StateFlow<Boolean> = _isLoggingIn

    private val _showErrorAlert = MutableSharedFlow<LoginErrorEvent>()
    val showErrorAlert: SharedFlow<LoginErrorEvent> = _showErrorAlert

    init {
        checkBanStatus()
        viewModelScope.launch {
            _isUserLoggedIn.value = loginUseCase.isUserLoggedIn()
        }
    }

    fun onCatalogDownloadStart() {
        voicePlayer.playVoiceAsset("sonidos/voces/voz_descargando.mp3")
        viewModelScope.launch {
            loadCatalogUseCase.execute().collect {
                _catalogDownloadState.value = it
                if (it is AuthCatalogRepository.LoadCatalogResultWithProgress.Success) {
                    voicePlayer.playVoiceAsset("sonidos/voces/voz_descarga_lista.mp3")
                } else if (it is AuthCatalogRepository.LoadCatalogResultWithProgress.Error) {
                    _loginSuccess.value = false
                    _isUserLoggedIn.value = loginUseCase.isUserLoggedIn()
                }
            }
        }
    }

    fun onUsernameChange(newUsername: String) {
        _username.value = newUsername
        _errorMessage.value = null // Clear error when user types
    }

    fun onPasswordChange(newPassword: String) {
        _password.value = newPassword
        _errorMessage.value = null // Clear error when user types
    }

    fun checkBanStatus() {
        if (loginUseCase.isBanned()) {
            _banMessage.value = "Usted ha sido baneado del servidor. Le quedan ${loginUseCase.getRemainingBanTime()} para poder intentar de nuevo."
        } else {
            _banMessage.value = null
        }
    }

    fun onLoginClick() {
        if (_isLoggingIn.value) return
        viewModelScope.launch {
            _errorMessage.value = null
            _loginSuccess.value = false
            checkBanStatus()

            if (loginUseCase.isBanned()) {
                return@launch
            }

            val trimmedUsername = _username.value.trim()
            if (trimmedUsername.isEmpty()) {
                _showErrorAlert.emit(LoginErrorEvent.MissingUsername)
                return@launch
            }

            if (_password.value.trim().isEmpty()) {
                _showErrorAlert.emit(LoginErrorEvent.MissingPassword)
                return@launch
            }

            _isLoggingIn.value = true
            try {
                when (val result = loginUseCase.execute(trimmedUsername, _password.value)) {
                    is LoginResult.Success -> {
                        _loginSuccess.value = true
                        _isUserLoggedIn.value = true
                        _banMessage.value = null
                    }
                    is LoginResult.Error -> {
                        checkBanStatus()
                        when (result.statusCode) {
                            401 -> _showErrorAlert.emit(LoginErrorEvent.InvalidCredentials)
                            403 -> _showErrorAlert.emit(LoginErrorEvent.Forbidden)
                            in 500..599 -> _showErrorAlert.emit(LoginErrorEvent.ServerError)
                            else -> _showErrorAlert.emit(
                                LoginErrorEvent.Unknown(
                                    if (result.statusCode != null) "${result.message} (Estado: ${result.statusCode})"
                                    else result.message
                                )
                            )
                        }
                    }
                    is LoginResult.Banned -> {
                        _errorMessage.value = "Demasiados intentos fallidos. Intente de nuevo más tarde."
                        checkBanStatus()
                    }
                }
            } finally {
                _isLoggingIn.value = false
            }
        }
    }

    private var welcomeSoundsJob: kotlinx.coroutines.Job? = null

    fun playWelcomeSounds() {
        welcomeSoundsJob?.cancel()
        welcomeSoundsJob = viewModelScope.launch {
            soundEffectsPlayer.loadAndPlaySoundAsset("sonidos/efectos/efecto_bienvenida.wav", 0.5f)
            delay(500)
            voicePlayer.playVoiceAsset("sonidos/voces/voz_bienvenida.mp3")
        }
    }

    fun stopCurrentVoice() {
        welcomeSoundsJob?.cancel()
        welcomeSoundsJob = null
        voicePlayer.stopVoice()
    }
}