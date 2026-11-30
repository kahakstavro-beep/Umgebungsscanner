package de.hhn.umgebungsscanner.scanner

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import de.hhn.umgebungsscanner.data.LocationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ScannerViewModel : ViewModel() {
    private val _location = MutableStateFlow<LocationResult?>(null)
    val location: StateFlow<LocationResult?> = _location.asStateFlow()

    private val _photo = MutableStateFlow<Bitmap?>(null)
    val photo: StateFlow<Bitmap?> = _photo.asStateFlow()

    fun onLocation(result: LocationResult?) { _location.value = result }
    fun onPhotoTaken(bitmap: Bitmap) { _photo.value = bitmap }
}