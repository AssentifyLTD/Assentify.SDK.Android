package com.assentify.sdk.Flow.FaceStep

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.assentify.sdk.AssentifySdkObject
import com.assentify.sdk.Base64ImageObject
import com.assentify.sdk.Core.Constants.ActiveLiveEvents
import com.assentify.sdk.Core.Constants.BrightnessEvents
import com.assentify.sdk.Core.Constants.FaceEvents
import com.assentify.sdk.Core.Constants.MotionType
import com.assentify.sdk.Core.Constants.StepperType
import com.assentify.sdk.Core.Constants.UiLanguage
import com.assentify.sdk.Core.Constants.ZoomType
import com.assentify.sdk.Core.Constants.getCurrentDateTimeForTracking
import com.assentify.sdk.Core.Constants.toBrush
import com.assentify.sdk.FaceMatch.FaceMatch
import com.assentify.sdk.FaceMatch.FaceMatchCallback
import com.assentify.sdk.FaceMatch.FaceMatchManual
import com.assentify.sdk.FaceMatch.FaceMatchResult
import com.assentify.sdk.FaceMatch.FaceResponseModel
import com.assentify.sdk.Flow.BlockLoader.BaseTheme
import com.assentify.sdk.Flow.FlowController.FlowController
import com.assentify.sdk.Flow.FlowController.InterFont
import com.assentify.sdk.Flow.FlowController.flowStrings
import com.assentify.sdk.Flow.ReusableComposable.Events.EventTypes
import com.assentify.sdk.Flow.ReusableComposable.ProgressStepper.ProgressStepper
import com.assentify.sdk.FlowEnvironmentalConditionsObject
import com.assentify.sdk.HasSubmittedObject.FaceModelObject
import com.assentify.sdk.IDImageObject
import com.assentify.sdk.Models.BaseResponseDataModel
import com.assentify.sdk.Models.getImageUrlFromBaseResponseDataModel


class FaceMatchActivity : FragmentActivity(), FaceMatchCallback {

    private val cs by lazy { flowStrings() }
    private var start = mutableStateOf(false)
    private var feedbackText = mutableStateOf("")
    private var uploadingProgress = mutableStateOf(0)
    private var eventTypes = mutableStateOf<String>(EventTypes.none)
    private var imageUrl = mutableStateOf<String>("")
    private var currentActiveLiveEvents = mutableStateOf<ActiveLiveEvents>(ActiveLiveEvents.Good)
    private var faceModel = mutableStateOf<FaceResponseModel?>(null)

    private var timeStarted = getCurrentDateTimeForTracking()

    private var isNavigating = false
    override fun onResume() {
        super.onResume()
        isNavigating = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        /** Track Progress **/
        val currentStep = FlowController.getCurrentStep()
        FlowController.trackProgress(
            currentStep = currentStep!!,
            response = null,
            inputData = FlowController.outputPropertiesToMap(currentStep.stepDefinition!!.outputProperties),
            status = "InProgress"
        )
        /***/

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    FaceMatchScanScreen(
                        activity = this@FaceMatchActivity,
                        onBack = {
                            onBackPressedDispatcher.onBackPressed()
                        },
                        onRetry = {
                            start.value = false;
                            feedbackText.value = "";
                            uploadingProgress.value = 0;
                            eventTypes.value = EventTypes.none;
                            imageUrl.value = "";
                        },
                        onScanRetry = {
                            onBackPressedDispatcher.onBackPressed()
                        },
                        onIDChange = {
                            FaceModelObject.setFaceModelObject(faceModel.value!!)
                            SupportingDocComposeActivity.start(context = this)
                        },
                        onNext = {
                            val outputProps: MutableMap<String, String> =
                                faceModel.value!!.faceExtractedModel!!.outputProperties!!
                                    .mapValues { it.value.toString() }
                                    .toMutableMap()
                            Base64ImageObject.clear();
                            IDImageObject.clear();

                            var isSkippedStatusKey = "";
                            outputProps.forEach {
                                if (it.key.contains("OnBoardMe_FaceImageAcquisition_IsSkippedStatus")) {
                                    isSkippedStatusKey = it.key
                                }
                            }
                            if (isSkippedStatusKey.isNotEmpty()) {
                                outputProps[isSkippedStatusKey] = it.toString();
                            }


                            if (!isNavigating) {
                                isNavigating = true
                                FlowController.makeCurrentStepDone(outputProps, timeStarted);
                                FlowController.naveToNextStep(context = this)

                            }
                        },
                        feedbackText = feedbackText.value,
                        imageUrl = imageUrl.value,
                        progress = uploadingProgress.value,
                        eventTypes = eventTypes.value,
                        faceModel = faceModel.value
                    )
                }
            }
        }
    }

    companion object {

        fun start(context: Context) {
            val intent = Intent(context, FaceMatchActivity::class.java)
            context.startActivity(intent)
        }
    }

    /**  Events **/

    override fun onCollectingManualImages() {
        runOnUiThread {
            feedbackText.value = cs.holdSteady
        }
    }

    override fun onSend() {
        runOnUiThread {
            start.value = true;
            eventTypes.value = EventTypes.onSend
        }
    }

    override fun onUploadingProgress(progress: Int) {
        runOnUiThread {
            uploadingProgress.value = progress;
        }
    }

    override fun onError(dataModel: BaseResponseDataModel) {
        runOnUiThread {
            start.value = false;
            feedbackText.value = ""
            eventTypes.value = EventTypes.onError
            imageUrl.value = getImageUrlFromBaseResponseDataModel(dataModel.response!!);
        }
        /** Track Progress **/
        val currentStep = FlowController.getCurrentStep()
        FlowController.trackProgress(
            currentStep = currentStep!!,
            response = "Error" + " - " + FlowController.extractAfterDash(dataModel.responseJsonObject?.optString("error")),
            inputData = FlowController.decodeToJsonObject(dataModel.response),
            status = "InProgress"
        )
        /***/
    }

    override fun onRetry(dataModel: BaseResponseDataModel) {
        runOnUiThread {
            start.value = false;
            feedbackText.value = ""
            eventTypes.value = EventTypes.onRetry
            try {
                imageUrl.value = getImageUrlFromBaseResponseDataModel(dataModel.response!!);
            } catch (e: Exception) {
                imageUrl.value = "";
            }
            /** Track Progress **/
            val currentStep = FlowController.getCurrentStep()
            FlowController.trackProgress(
                currentStep = currentStep!!,
                response = "Retry" + " - " + FlowController.extractAfterDash(dataModel.responseJsonObject?.optString("error")),
                inputData = FlowController.decodeToJsonObject(dataModel.response),
                status = "InProgress"
            )
            /***/

        }
    }

    override fun onComplete(dataModel: FaceResponseModel) {
        runOnUiThread {
            faceModel.value = dataModel;
            start.value = false;
            feedbackText.value = ""
            eventTypes.value = EventTypes.onComplete
        }
        /** Track Progress **/
        val currentStep = FlowController.getCurrentStep()
        FlowController.trackProgress(
            currentStep = currentStep!!,
            response = "Completed",
            inputData = dataModel.faceExtractedModel!!.outputProperties,
            status = "InProgress"
        )
        /***/
    }

    override fun onLivenessUpdate(dataModel: BaseResponseDataModel) {
        runOnUiThread {
            start.value = false;
            feedbackText.value = ""
            eventTypes.value = EventTypes.onLivenessUpdate
            imageUrl.value = getImageUrlFromBaseResponseDataModel(dataModel.response!!);
        }
        /** Track Progress **/
        val currentStep = FlowController.getCurrentStep()
        FlowController.trackProgress(
            currentStep = currentStep!!,
            response = "LivenessUpdate" + " - " + FlowController.extractAfterDash(dataModel.responseJsonObject?.optString("error")),
            inputData = FlowController.decodeToJsonObject(dataModel.response),
            status = "InProgress"
        )
        /***/
    }

    override fun onCurrentLiveMoveChange(activeLiveEvents: ActiveLiveEvents) {
        runOnUiThread {
            currentActiveLiveEvents.value = activeLiveEvents;
            if (activeLiveEvents != ActiveLiveEvents.Good) {
                when (activeLiveEvents) {
                    ActiveLiveEvents.YawLeft -> feedbackText.value = cs.moveFaceLeft
                    ActiveLiveEvents.YawRight -> feedbackText.value = cs.moveFaceRight
                    ActiveLiveEvents.PitchUp -> feedbackText.value = cs.moveFaceUp
                    ActiveLiveEvents.PitchDown -> feedbackText.value = cs.moveFaceDown
                    ActiveLiveEvents.WinkLeft -> feedbackText.value = cs.winkLeftEye
                    ActiveLiveEvents.WinkRight -> feedbackText.value = cs.winkRightEye
                    ActiveLiveEvents.BLINK -> feedbackText.value = cs.blinkEyes
                    ActiveLiveEvents.Good -> feedbackText.value = ""
                }
            }
        }

    }

    override fun onEnvironmentalConditionsChange(
        brightnessEvents: BrightnessEvents,
        motion: MotionType,
        faceEvents: FaceEvents,
        zoomType: ZoomType,
        detectedFaces: Int,
        isCentered: Boolean,
    ) {
        runOnUiThread {
            if (start.value == false && currentActiveLiveEvents.value == ActiveLiveEvents.Good) {
                if (detectedFaces > 1) {
                    feedbackText.value = cs.multipleFacesDetected
                } else if (zoomType != ZoomType.SENDING && zoomType != ZoomType.NO_DETECT) {
                    if (zoomType == ZoomType.ZOOM_IN) {
                        feedbackText.value = cs.moveFaceCloser
                    }
                    if (zoomType == ZoomType.ZOOM_OUT) {
                        feedbackText.value = cs.moveFaceFurther
                    }
                } else if (motion != MotionType.SENDING && motion != MotionType.NO_DETECT) {
                    feedbackText.value = cs.holdYourHand

                } else if (brightnessEvents != BrightnessEvents.Good) {
                    if (brightnessEvents == BrightnessEvents.TooDark) {
                        feedbackText.value = cs.increaseLighting
                    }
                    if (brightnessEvents == BrightnessEvents.TooBright) {
                        feedbackText.value = cs.reduceLighting
                    }
                } else if (faceEvents != FaceEvents.Good && faceEvents != FaceEvents.NO_DETECT) {
                    if (faceEvents == FaceEvents.RollLeft) {
                        feedbackText.value = cs.tiltHeadRight
                    }
                    if (faceEvents == FaceEvents.RollRight) {
                        feedbackText.value = cs.tiltHeadLeft
                    }
                    if (faceEvents == FaceEvents.YawLeft) {
                        feedbackText.value = cs.turnHeadRight
                    }
                    if (faceEvents == FaceEvents.YawRight) {
                        feedbackText.value = cs.turnHeadLeft
                    }
                    if (faceEvents == FaceEvents.PitchUp) {
                        feedbackText.value = cs.lowerHead
                    }
                    if (faceEvents == FaceEvents.PitchDown) {
                        feedbackText.value = cs.raiseHead
                    }
                } else {
                    if (motion == MotionType.SENDING && zoomType == ZoomType.SENDING && brightnessEvents == BrightnessEvents.Good && faceEvents == FaceEvents.Good) {
                        feedbackText.value = cs.holdSteady
                    }
                    if (motion == MotionType.NO_DETECT && zoomType == ZoomType.NO_DETECT && faceEvents == FaceEvents.NO_DETECT) {
                        feedbackText.value = cs.faceWithinCircle
                    } else if (!isCentered) {
                        feedbackText.value = cs.centerFace
                    }
                }
            } else {
                if (currentActiveLiveEvents.value == ActiveLiveEvents.Good) {
                    feedbackText.value = ""
                }
            }
        }
    }

}

@Composable
fun FaceMatchScanScreen(
    activity: FaceMatchActivity,
    onBack: () -> Unit = {},
    onRetry: () -> Unit = {},
    onScanRetry: () -> Unit = {},
    onIDChange: () -> Unit = {},
    onNext: (isSkip: Boolean) -> Unit = {},
    feedbackText: String,
    imageUrl: String,
    progress: Int,
    eventTypes: String,
    faceModel: FaceResponseModel?,
) {


    var isManual by remember { mutableStateOf<Boolean>(false) }
    var isCollectingManualImages by remember { mutableStateOf<Boolean>(false) }
    val assentifySdk = AssentifySdkObject.getAssentifySdkObject()
    val flowEnv = FlowEnvironmentalConditionsObject.getFlowEnvironmentalConditions()


    var faceMatch by remember { mutableStateOf<FaceMatch?>(null) }
    var faceMatchManual by remember { mutableStateOf<FaceMatchManual?>(null) }

    val layoutDirection = if (BaseTheme.BaseUiLanguage == UiLanguage.Arabic)
        LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Box(modifier = Modifier.fillMaxSize()) {

            if (eventTypes != EventTypes.none) {
                if (eventTypes == EventTypes.onSend) {
                    OnFaceSendScreen(progress)
                }
                if (eventTypes == EventTypes.onRetry || eventTypes == EventTypes.onError || eventTypes == EventTypes.onLivenessUpdate) {
                    OnFaceErrorScreen(imageUrl, isLiveError = eventTypes == EventTypes.onLivenessUpdate, onRetry = {
                        onRetry();
                    })
                }
                if (eventTypes == EventTypes.onComplete) {
                    FaceResultScreen(faceModel!!, onNext = {
                        if (isManual) {
                            faceMatchManual!!.stopScanning()
                        } else {
                            faceMatch!!.stopScanning()
                        }
                        onNext(it);
                    }, onRetry = {
                        onScanRetry();
                    }, onIDChange = {
                        if (isManual) {
                            faceMatchManual!!.stopScanning()
                        } else {
                            faceMatch!!.stopScanning()
                        }
                        onIDChange();
                    })
                }

            }
            AndroidView(
                modifier = if (eventTypes != EventTypes.none) Modifier.size(0.dp) else Modifier.fillMaxSize(),
                factory = { context ->
                    val container = FrameLayout(context).apply {
                        id = View.generateViewId()
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }

                    val result = assentifySdk.startFaceMatch(
                        activity,
                        Base64ImageObject.getImage()!!,
                        showCountDown = BaseTheme.ShowCountDown,
                        stepId = FlowController.getCurrentStep()!!.stepDefinition!!.stepId
                    )

                    val fm = activity.supportFragmentManager
                    val tx = fm.beginTransaction()
                    when (result) {
                        is FaceMatchResult.Manual -> {
                            isManual = true;
                            faceMatchManual = result.data
                            tx.replace(container.id, result.data)
                        }
                        is FaceMatchResult.Auto -> {
                            result.data.activeLivenessTimeoutMs = 180_000L;
                            isManual = false;
                            faceMatch = result.data
                            tx.replace(container.id, result.data)
                        }
                    }
                    tx.commitAllowingStateLoss()
                    container
                },

                )



            DisposableEffect(isManual, faceMatch, faceMatchManual) {
                onDispose {
                    try {
                        if (isManual) {
                            faceMatchManual?.stopScanning()
                        } else {
                            faceMatch?.stopScanning()
                        }
                    } catch (_: Exception) { /* ignore */
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                if (eventTypes == EventTypes.none || BaseTheme.StepperType == StepperType.Normal) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            if (isManual) {
                                faceMatchManual!!.stopScanning()
                            } else {
                                faceMatch!!.stopScanning()
                            }
                            onBack()
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = BaseTheme.BaseTextColor,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(BaseTheme.BaseLogo)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Logo",
                            modifier = Modifier
                                .size(40.dp)
                                .align(Alignment.CenterVertically),
                            contentScale = ContentScale.Fit
                        )

                        Spacer(Modifier.weight(1f))
                        Spacer(Modifier.size(48.dp))
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (eventTypes != EventTypes.none) {
                    ProgressStepper(
                        onBack = { onBack() },
                        normalModifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        percentageBased = Modifier
                            .fillMaxWidth().padding(horizontal = 0.dp).padding(top = 20.dp)
                    )
                }
            }

            if (eventTypes == EventTypes.none) {

                // ---------- TOP: the instruction (auto and manual) ----------
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .align(Alignment.TopCenter)
                        .padding(start = 20.dp, end = 20.dp, top = 64.dp)       // under the back / logo row
                ) {
                    FaceLivenessFeedback(text = feedbackText)
                }

                // ---------- BOTTOM: the take-photo button (manual only, hidden while images are collected) ----------
                if (isManual && feedbackText.isEmpty()) {
                    Button(
                        onClick = {
                            faceMatchManual!!.takePicture();
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(vertical = 25.dp, horizontal = 25.dp)
                            .fillMaxWidth().background(
                                brush = BaseTheme.BaseClickColor!!.toBrush(),
                                shape = RoundedCornerShape(28.dp)
                            )
                    ) {
                        Text(
                            flowStrings().takePhoto,
                            fontFamily = InterFont,
                            color = BaseTheme.BaseSecondaryTextColor,
                            fontWeight = BaseTheme.BaseClickFontWeight,
                            modifier = Modifier.padding(vertical = 7.dp)
                        )
                    }
                }
            }

        }
    }
}

/**
 * The instruction in a rounded container (FieldColor background, BaseTextColor text).
 * Same design as the ID / passport screens' LivenessFeedback (the face step has no tilt meter).
 */
@Composable
private fun FaceLivenessFeedback(text: String) {
    val accent = remember(BaseTheme.BaseAccentColor) {
        Color(android.graphics.Color.parseColor(BaseTheme.BaseAccentColor))
    }

    AnimatedVisibility(
        visible = text.isNotEmpty(),
        enter = fadeIn(tween(200)) + slideInVertically(tween(250)) { -it / 3 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { -it / 3 },
    ) {
        Column(
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .shadow(elevation = 6.dp, shape = RoundedCornerShape(16.dp), clip = false)
                .clip(RoundedCornerShape(16.dp))
                .background(BaseTheme.FieldColor)
                .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .animateContentSize(tween(220)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Crossfade(targetState = text, animationSpec = tween(220), label = "faceFeedbackText") { current ->
                if (current.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        FacePulsingDot(color = accent, active = true)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            current,
                            color = BaseTheme.BaseTextColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** A small dot that gently pulses while the user still has something to do. */
@Composable
private fun FacePulsingDot(color: Color, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (active) 1.6f else 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseScale"
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(14.dp)) {
        Box(                                                     // soft halo
            Modifier
                .size(8.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (active) 0.35f else 0f }
                .clip(CircleShape)
                .background(color)
        )
        Box(                                                     // solid centre
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}