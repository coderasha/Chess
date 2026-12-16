package com.chessking.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class AudioChatManager(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioRecord: AudioRecord? = null
    private var isRecording = false

    private val _isAudioEnabled = MutableStateFlow(false)
    val isAudioEnabled: StateFlow<Boolean> = _isAudioEnabled

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted

    private val _isOpponentMuted = MutableStateFlow(false)
    val isOpponentMuted: StateFlow<Boolean> = _isOpponentMuted

    fun initialize() {
        // Request audio focus for communication
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val focusRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(audioAttributes)
                .setOnAudioFocusChangeListener { }
                .build()
        } else {
            null
        }

        // Set audio mode for voice communication
        audioManager.mode = AudioManager.MODE_NORMAL
    }

    fun startAudio() {
        if (_isAudioEnabled.value) return

        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = false

        _isAudioEnabled.value = true
        _isMuted.value = false
        updateAudioState()
    }

    fun stopAudio() {
        _isAudioEnabled.value = false
        stopRecording()
        audioManager.mode = AudioManager.MODE_NORMAL
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        updateAudioState()
    }

    fun muteOpponent() {
        _isOpponentMuted.value = true
    }

    fun unmuteOpponent() {
        _isOpponentMuted.value = false
    }

    fun toggleOpponentMute() {
        _isOpponentMuted.value = !_isOpponentMuted.value
    }

    private fun updateAudioState() {
        if (_isAudioEnabled.value && !_isMuted.value && !isRecording) {
            startRecording()
        } else if (isRecording && (_isMuted.value || !_isAudioEnabled.value)) {
            stopRecording()
        }
    }

    private fun startRecording() {
        try {
            val sampleRate = 16000
            val channelConfig = android.media.AudioFormat.CHANNEL_IN_MONO
            val audioFormat = android.media.AudioFormat.ENCODING_PCM_16BIT
            val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize
            )

            audioRecord?.startRecording()
            isRecording = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopRecording() {
        try {
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
            isRecording = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun cleanup() {
        stopRecording()
        stopAudio()
    }
}

