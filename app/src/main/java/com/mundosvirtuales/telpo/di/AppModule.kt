package com.mundosvirtuales.telpo.di

import com.mundosvirtuales.telpo.data.camera.UVCCameraManager
import com.mundosvirtuales.telpo.data.detector.ObjectDetector
import com.mundosvirtuales.telpo.data.detector.YoloDetector
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ActivityComponent

@Module
@InstallIn(ActivityComponent::class)
abstract class AppModule {

    @Binds
    abstract fun bindObjectDetector(
        yoloDectectorImpl: YoloDetector
    ): ObjectDetector

    @Binds
    abstract fun bindUVCamera(
        uvcCameraManager: UVCCameraManager
    ): UVCCameraManager

}