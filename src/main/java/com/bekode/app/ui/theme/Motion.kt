package com.bekode.app.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween

/**
 * Single source of truth for motion.
 *
 * Restrained, flat, and immediate: calm eased tweens with zero overshoot or bounce.
 * Helper names stay stable so every call site adopts the tighter timing at once.
 */
fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 150, easing = FastOutSlowInEasing)

fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 120, easing = FastOutSlowInEasing)

fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 180, easing = FastOutSlowInEasing)

fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 150, easing = FastOutSlowInEasing)

fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 110, easing = FastOutSlowInEasing)

fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 200, easing = FastOutSlowInEasing)

fun <T> expressiveSpatialSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 150, easing = FastOutSlowInEasing)

fun <T> expressiveEffectsSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 130, easing = FastOutSlowInEasing)

fun <T> expressiveDefaultSpatialSpec(): FiniteAnimationSpec<T> =
    tween(durationMillis = 160, easing = FastOutSlowInEasing)
