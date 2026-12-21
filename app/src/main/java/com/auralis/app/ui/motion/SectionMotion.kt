package com.auralis.app.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.using
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.auralis.app.ui.glass.rememberReduceMotion
import com.auralis.app.ui.theme.AuralisMotion

/**
 * Reveals or removes a conditional section with a creamy fade and soft vertical expansion.
 * Snaps without animation when system animations are turned off.
 */
@Composable
fun CreamyAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    label: String = "sectionVisibility",
    content: @Composable () -> Unit,
) {
    if (rememberReduceMotion()) {
        if (visible) Box(modifier = modifier) { content() }
        return
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(AuralisMotion.tweenCreamy(AuralisMotion.Fast)) +
            expandVertically(
                animationSpec = AuralisMotion.tweenCreamy(AuralisMotion.Medium),
                expandFrom = Alignment.Top,
            ),
        exit = fadeOut(AuralisMotion.tweenCreamy(AuralisMotion.Fast)) +
            shrinkVertically(
                animationSpec = AuralisMotion.tweenCreamy(AuralisMotion.Medium),
                shrinkTowards = Alignment.Top,
            ),
        label = label,
    ) {
        content()
    }
}

/**
 * Cross-fades changing values such as counters and status labels, with a soft size settle.
 * Snaps directly to the target when system animations are turned off.
 */
@Composable
fun <S> CreamyAnimatedContent(
    targetState: S,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    label: String = "contentChange",
    content: @Composable (S) -> Unit,
) {
    if (rememberReduceMotion()) {
        Box(modifier = modifier, contentAlignment = contentAlignment) {
            content(targetState)
        }
        return
    }
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(AuralisMotion.tweenCreamy(AuralisMotion.Fast)) togetherWith
                fadeOut(AuralisMotion.tweenCreamy(AuralisMotion.Fast))).using(
                SizeTransform(clip = false) { _, _ -> AuralisMotion.springSoftSize }
            )
        },
        contentAlignment = contentAlignment,
        label = label,
    ) { state ->
        content(state)
    }
}

/**
 * Cross-fades changing content with a creamy tween and fixed layout bounds.
 * Snaps directly to the target when system animations are turned off.
 */
@Composable
fun <S> CreamyCrossfade(
    targetState: S,
    modifier: Modifier = Modifier,
    label: String = "contentCrossfade",
    content: @Composable (S) -> Unit,
) {
    if (rememberReduceMotion()) {
        Box(modifier = modifier) { content(targetState) }
        return
    }
    Crossfade(
        targetState = targetState,
        modifier = modifier,
        animationSpec = AuralisMotion.tweenCreamy(AuralisMotion.Fast),
        label = label,
    ) { state ->
        content(state)
    }
}

/**
 * Fades a conditional lazy-list item in and out and eases its placement.
 * No-op when system animations are turned off.
 */
@Composable
fun LazyItemScope.creamyItemReveal(): Modifier {
    if (rememberReduceMotion()) return Modifier
    return Modifier.animateItem(
        fadeInSpec = AuralisMotion.tweenCreamy(AuralisMotion.Fast),
        placementSpec = AuralisMotion.tweenCreamy(AuralisMotion.Medium),
        fadeOutSpec = AuralisMotion.tweenCreamy(AuralisMotion.Fast),
    )
}

/**
 * Animates height changes from inline conditional content with a soft spring.
 * No-op when system animations are turned off.
 */
@Composable
fun Modifier.creamyContentSize(alignment: Alignment = Alignment.TopStart): Modifier {
    if (rememberReduceMotion()) return this
    return animateContentSize(
        animationSpec = AuralisMotion.springSoftSize,
        alignment = alignment,
    )
}
