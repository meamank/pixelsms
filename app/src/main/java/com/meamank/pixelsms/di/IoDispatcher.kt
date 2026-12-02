package com.meamank.pixelsms.di

/**
 * Marker for the IO dispatcher parameter of the ported finance ViewModels.
 *
 * ClearSMS resolves this through Hilt's `@IoDispatcher` qualifier. PixelSMS
 * constructs the ViewModels through a manual factory, so the annotation is
 * purely documentary here.
 */
@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD)
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
