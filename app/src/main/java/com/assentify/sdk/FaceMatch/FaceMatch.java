package com.assentify.sdk.FaceMatch;

import static com.assentify.sdk.CheckEnvironment.DetectZoomKt.ZoomLimit;
import static com.assentify.sdk.Core.Constants.ConstantsValuesKt.getVideoPath;
import static com.assentify.sdk.Core.Constants.FaceEventsKt.getRandomEvents;

import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.assentify.sdk.CameraPreview;
import com.assentify.sdk.CheckEnvironment.DetectIfRectFInsideTheScreen;
import com.assentify.sdk.CheckEnvironment.DetectZoom;
import com.assentify.sdk.Core.Constants.EventsErrorMessages;
import com.assentify.sdk.Core.Constants.FaceEventStatus;
import com.assentify.sdk.logging.BugsnagObject;
import com.assentify.sdk.Core.Constants.ActiveLiveEvents;
import com.assentify.sdk.Core.Constants.ActiveLiveType;
import com.assentify.sdk.Core.Constants.BlockType;
import com.assentify.sdk.Core.Constants.BrightnessEvents;
import com.assentify.sdk.Core.Constants.ConstantsValues;
import com.assentify.sdk.Core.Constants.EnvironmentalConditions;
import com.assentify.sdk.Core.Constants.FaceEvents;
import com.assentify.sdk.Core.Constants.HubConnectionFunctions;
import com.assentify.sdk.Core.Constants.HubConnectionTargets;
import com.assentify.sdk.Core.Constants.MotionType;
import com.assentify.sdk.Core.Constants.RemoteProcessing;
import com.assentify.sdk.Core.Constants.ZoomType;
import com.assentify.sdk.Core.FileUtils.AssetsAudioPlayer;
import com.assentify.sdk.Core.FileUtils.ImageUtils;
import com.assentify.sdk.Models.BaseResponseDataModel;
import com.assentify.sdk.CheckEnvironment.DetectMotion;
import com.assentify.sdk.CheckEnvironment.ImageBrightnessChecker;
import com.assentify.sdk.ProcessingRHub.RemoteProcessingCallback;
import com.assentify.sdk.RemoteClient.Models.ConfigModel;
import com.assentify.sdk.RemoteClient.Models.StepDefinitions;
import com.assentify.sdk.RemoteClient.RemoteClient;
import com.assentify.sdk.tflite.Classifier;
import com.assentify.sdk.tflite.FaceQualityCheck.FaceEventCallback;
import com.assentify.sdk.tflite.FaceQualityCheck.FaceQualityCheck;
import com.assentify.sdk.tflite.FaceQualityCheck.FrontalFaceChecker;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import kotlin.Pair;
import kotlin.Unit;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;


public class FaceMatch extends CameraPreview implements RemoteProcessingCallback {


    private FaceMatchCallback faceMatchCallback;
    private  EnvironmentalConditions environmentalConditions;
    private String secondImage = "";
    private Bitmap croppedBitmap = null;
    private double brightness;
    private List<Bitmap> highQualityBitmaps = new ArrayList<>();

    private RemoteProcessing remoteProcessing;
    private boolean start = true;
    private String apiKey = "";
    private List<? extends Classifier.Recognition> results = new ArrayList<>();

    Boolean performLivenessFace;

    Boolean performPassiveLivenessFace;
    Boolean performPassiveLivenessFaceChanged = false;
    // passive liveness value from the step config, restored after a timeout
    private Boolean originalPerformPassiveLivenessFace = null;

    private Bitmap imageDuringActiveLiveness = null;
    Boolean saveCapturedVideo;
    Boolean storeImageStream;
    ConfigModel configModel;

    String stepId;
    Boolean showCountDownView = true;
    Boolean isCountDownStarted = true;
    private MotionType motion = MotionType.NO_DETECT;

    private ZoomType zoom = ZoomType.NO_DETECT;
    private RectF rectFCard = new RectF();
    private List<RectF> motionRectF = new ArrayList<>();

    private List<MotionType> sendingFlags = new ArrayList<>();

    private List<ZoomType> sendingFlagsZoom = new ArrayList<>();
    private ExecutorService createByteArray = Executors.newSingleThreadExecutor();

    private String faceMatch = "FaceMatch";
    private int videoCounter = -1;

    private DetectIfRectFInsideTheScreen detectIfInsideTheScreen = new DetectIfRectFInsideTheScreen();
    private boolean isRectFInsideTheScreen = false;

    private FaceQualityCheck faceQualityCheck = null;
    private FrontalFaceChecker frontalFaceChecker  = null;
    private FaceEvents faceEvent = FaceEvents.NO_DETECT;


    private List<FaceEventStatus> eventCompletionList = new ArrayList<>();

    private volatile Boolean startActiveLiveCheck = true;
    private volatile Boolean hasMoved = true;
    private CountDownTimer activeLiveTimer;

    private AssetsAudioPlayer audioPlayer;

    List<byte[]> clips = new ArrayList<>();

    private List<Bitmap> livenessCheckArray = new ArrayList<>();

    private int localLivenessLimit;

    private long lastProcessedTime = 0L;

    // ---- Active liveness timeout ----
    /** Default active liveness timeout (30 s). */
    public static final long DEFAULT_ACTIVE_LIVENESS_TIMEOUT_MS = 60_000L;
    /** Current timeout, can be changed with setActiveLivenessTimeoutMs(...). */
    private volatile long activeLivenessTimeoutMs = DEFAULT_ACTIVE_LIVENESS_TIMEOUT_MS;
    private final Handler activeLivenessTimeoutHandler = new Handler(Looper.getMainLooper());
    private final Runnable activeLivenessTimeoutRunnable = this::onActiveLivenessTimeout;
    private volatile boolean activeLivenessTimeoutArmed = false;
    private volatile boolean timeoutUploadInFlight = false;
    private volatile Bitmap lastFaceBitmap = null;

    public FaceMatch() {
    }

    int livnessRetryCount = 0;
    int retryCount = 0;
    public FaceMatch(ConfigModel configModel, EnvironmentalConditions environmentalConditions, String apiKey,
                     Boolean performLivenessFace,
                     Boolean showCountDownView
    ) {
        this.apiKey = apiKey;
        this.performLivenessFace = performLivenessFace;
        this.environmentalConditions = environmentalConditions;
        if (this.performLivenessFace && this.environmentalConditions.getActiveLiveType() != ActiveLiveType.NONE && environmentalConditions.getActiveLivenessCheckCount() != 0) {
            fillCompletionMap();
            enableActiveLive(true);
        } else {
            startActiveLiveCheck = false;
            eventCompletionList = new ArrayList<>();
        }
        frontCamera();
        this.configModel = configModel;
        this.showCountDownView = showCountDownView;
        setEnvironmentalConditions(this.environmentalConditions);

    }

    /**
     * Sets the active liveness timeout in milliseconds.
     * Values <= 0 fall back to DEFAULT_ACTIVE_LIVENESS_TIMEOUT_MS (30_000L).
     * Takes effect the next time the timeout is started.
     */
    public void setActiveLivenessTimeoutMs(long timeoutMs) {
        this.activeLivenessTimeoutMs = timeoutMs > 0 ? timeoutMs : DEFAULT_ACTIVE_LIVENESS_TIMEOUT_MS;
    }

    public long getActiveLivenessTimeoutMs() {
        return activeLivenessTimeoutMs;
    }

    public void setStepId(String stepId) {
        this.stepId = stepId;
        if (this.stepId == null) {
            long stepsCount = this.configModel.getStepDefinitions().stream()
                    .filter(item -> item.getStepDefinition().equals("FaceImageAcquisition"))
                    .count();

            if (stepsCount == 1) {
                for (StepDefinitions item : this.configModel.getStepDefinitions()) {
                    if (item.getStepDefinition().equals("FaceImageAcquisition")) {
                        this.stepId = String.valueOf(item.getStepId());
                        break;
                    }
                }
            } else {
                if (this.stepId == null) {
                    throw new IllegalArgumentException("Step ID is required because multiple 'FaceImage Acquisition' steps are present.");
                }
            }
        }
        for (StepDefinitions item : configModel.getStepDefinitions()) {
            if (Integer.parseInt(this.stepId) == item.getStepId()) {
                if (performPassiveLivenessFace == null) {
                    performPassiveLivenessFace = item.getCustomization().getPerformLivenessDetection();
                }
                if (saveCapturedVideo == null) {
                    saveCapturedVideo = item.getCustomization().getSaveCapturedVideo();
                }
                if (storeImageStream == null) {
                    storeImageStream = item.getCustomization().getStoreImageStream();
                }

            }
        }
        if (originalPerformPassiveLivenessFace == null) {
            originalPerformPassiveLivenessFace = performPassiveLivenessFace;
        }
        if (this.performPassiveLivenessFace) {
            localLivenessLimit = 12;
        } else {
            localLivenessLimit = 0;
        }
    }


    public void setFaceMatchCallback(FaceMatchCallback faceMatchCallback) {
        this.faceMatchCallback = faceMatchCallback;
    }

    public void setSecondImage(String secondImage) {
        this.secondImage = secondImage;
        try {
            remoteProcessing = new RemoteProcessing();
            remoteProcessing.setCallback(this);
        } catch (Exception e) {
        }

    }


    @Override
    protected void processImage(@NonNull Bitmap croppedBitmap, @NonNull Bitmap normalImage, @NonNull List<? extends Classifier.Recognition> results, @NonNull List<Pair<RectF, String>> listScaleRectF, int previewWidth, int previewHeight) {
        if (getActivity() != null) {
            BugsnagObject.INSTANCE.initialize(getActivity().getApplicationContext(), configModel);
        }


        if (startActiveLiveCheck && performLivenessFace && hasMoved && this.environmentalConditions.getActiveLiveType() != ActiveLiveType.NONE && environmentalConditions.getActiveLivenessCheckCount() != 0) {
            hasMoved = false;
            nextMove();
        } else {
            if (areAllEventsDone()) {
                faceMatchCallback.onCurrentLiveMoveChange(ActiveLiveEvents.Good);
            }

        }

        // Arm the timeout on the first frame of an active liveness session
        // (from the beginning, or after the switch to active liveness).
        // Once armed it keeps running until it fires, all moves are done, or the session stops.
        if (isActiveLivenessRunning() && !activeLivenessTimeoutArmed && !timeoutUploadInFlight) {
            startActiveLivenessTimeout();
        }

        if (faceQualityCheck == null) {
            faceQualityCheck = new FaceQualityCheck();
        }
        if (frontalFaceChecker == null) {
            frontalFaceChecker = new FrontalFaceChecker();
        }


        if (audioPlayer == null) {
            if (getActivity() != null) {
                audioPlayer = new AssetsAudioPlayer(getActivity());
            }
        }


        this.results = results;
        if (hasFace()) {
            faceQualityCheck.checkFaceQualityAndExpressions(normalImage, new FaceEventCallback() {
                        @Override
                        public void onFaceEventDetected(FaceEvents result) {
                            if(performPassiveLivenessFaceChanged == true){
                                if(result == FaceEvents.Good){
                                    if(!areAllEventsDone()){
                                        if(imageDuringActiveLiveness == null){
                                            imageDuringActiveLiveness = normalImage;
                                        }
                                        frontalFaceChecker.check(normalImage, 0, frontalFaceCheckerResult -> {
                                            if (frontalFaceCheckerResult == null) {
                                                return Unit.INSTANCE;
                                            }
                                            imageDuringActiveLiveness = normalImage;
                                            return Unit.INSTANCE;
                                        });
                                    }
                                }
                            }
                            if(areAllEventsDone()){
                                if(result == FaceEvents.BLINK){
                                    faceEvent =  FaceEvents.Good;
                                }else {
                                    faceEvent = result;
                                }
                            }else {
                                faceEvent = result;
                            }
                            if (startActiveLiveCheck && performLivenessFace && environmentalConditions.getActiveLiveType() != ActiveLiveType.NONE && environmentalConditions.getActiveLivenessCheckCount() != 0) {
                                if (environmentalConditions.getActiveLiveType() == ActiveLiveType.Actions) {
                                    isSpecificItemFlagEqualToActions(faceEvent);
                                }
                                if (environmentalConditions.getActiveLiveType() == ActiveLiveType.Wink || environmentalConditions.getActiveLiveType() == ActiveLiveType.BLINK) {
                                    isSpecificItemFlagEqualToWinkAndBLINK(result);
                                }
                            }
                        }
                    }, ImageUtils.getRecommendedDelayForFaceCheck(getActivity())
            );
            listScaleRectF.forEach((item) -> {
                if (item.component2().contains(ConstantsValues.FaceName)) {
                    isRectFInsideTheScreen = detectIfInsideTheScreen.isRectFWithinMargins(item.component1(), previewWidth, previewHeight);
                }
            });
        } else {
            if (start) {
                livenessCheckArray.clear();
                highQualityBitmaps.clear();
                faceEvent = FaceEvents.NO_DETECT;
            }
        }

        this.croppedBitmap = croppedBitmap;
        for (final Classifier.Recognition result : results) {
            final RectF location = result.getLocation();
            if (result.getDetectedClass() == 1) {
                rectFCard = new RectF(location.left, location.top, location.right, location.bottom);
                motionRectF.add(rectFCard);
            }
        }

        if (motion == MotionType.SENDING) {
            if (isRectFInsideTheScreen && faceEvent == FaceEvents.Good && zoom == ZoomType.SENDING && environmentalConditions.checkConditions(brightness, environmentalConditions) == BrightnessEvents.Good) {
                if (performPassiveLivenessFace && start) {
                    if (livenessCheckArray.size() < localLivenessLimit) {
                        long currentTime = System.currentTimeMillis();
                        if (currentTime - lastProcessedTime > ImageUtils.getDynamicDelay(getActivity())) {
                            livenessCheckArray.add(normalImage);
                            lastProcessedTime = currentTime;
                        }

                    }
                }
                if(start){
                    highQualityBitmaps.add(normalImage);
                    lastFaceBitmap = highQualityBitmaps.get(highQualityBitmaps.size() / 2);
                }
                setRectFCustomColor(ConstantsValues.DetectColor, environmentalConditions.getEnableDetect(), environmentalConditions.getEnableGuide(), start);
            } else {
                if (start) {
                    livenessCheckArray.clear();
                    highQualityBitmaps.clear();
                }
                setRectFCustomColor(environmentalConditions.getHoldHandColor(), environmentalConditions.getEnableDetect(), environmentalConditions.getEnableGuide(), start);
            }
        } else {
            if (start) {
                livenessCheckArray.clear();
                highQualityBitmaps.clear();
            }
            setRectFCustomColor(environmentalConditions.getHoldHandColor(), environmentalConditions.getEnableDetect(), environmentalConditions.getEnableGuide(), start);
        }

        checkEnvironment();
    }


    protected void checkEnvironment() {
        if (getActivity() != null && !getActivity().isFinishing() && !getActivity().isDestroyed()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (hasFace() && start) {
                    startRecording();
                }
            }
            ImageBrightnessChecker imageBrightnessChecker = new ImageBrightnessChecker();
            DetectMotion detectMotion = new DetectMotion();
            DetectZoom detectZoom = new DetectZoom();
            brightness = imageBrightnessChecker.getAverageBrightness(croppedBitmap);
            try {
                if (motionRectF.size() >= 2) {
                    if (results.isEmpty()) {
                        motionRectF.clear();
                        sendingFlags.clear();
                        sendingFlagsZoom.clear();
                        motion = MotionType.NO_DETECT;
                        zoom = ZoomType.NO_DETECT;
                    } else {
                        motion = detectMotion.calculatePercentageChangeFace(motionRectF.get(motionRectF.size() - 2), motionRectF.get(motionRectF.size() - 1));
                        zoom = detectZoom.calculateFacePercentageChangeWidth(motionRectF.get(motionRectF.size() - 1));
                        if (motion == MotionType.SENDING && zoom == ZoomType.SENDING) {
                            sendingFlags.add(MotionType.SENDING);
                            sendingFlagsZoom.add(ZoomType.SENDING);
                        } else {
                            sendingFlags.clear();
                            sendingFlagsZoom.clear();
                        }
                    }
                }
            } catch (Exception e) {
                motionRectF.clear();
                sendingFlags.clear();
                sendingFlagsZoom.clear();
                motion = MotionType.NO_DETECT;
                zoom = ZoomType.NO_DETECT;
            }

            if (this.showCountDownView) {
                if (!hasFace() || !isRectFInsideTheScreen || faceEvent != FaceEvents.Good || zoom != ZoomType.SENDING) {
                    stopCountDown();
                    isCountDownStarted = true;
                }
            }
            if (environmentalConditions.checkConditions(
                    brightness, environmentalConditions
            ) == BrightnessEvents.Good && motion == MotionType.SENDING && zoom == ZoomType.SENDING && faceEvent == FaceEvents.Good) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    if (start && highQualityBitmaps.size() != 0 && sendingFlags.size() > 2 && isRectFInsideTheScreen && sendingFlagsZoom.size() > ZoomLimit
                            && livenessCheckArray.size() == localLivenessLimit) {
                        if (hasFace()) {
                            if (this.showCountDownView) {
                                showCountDown(new CountDownCallback() {
                                    @Override
                                    public void onCountDownFinished() {
                                        if (start) {
                                            isCountDownStarted = true;
                                            stopRecording();
                                        }
                                    }
                                }, environmentalConditions.getCountDownNumbersColor(), isCountDownStarted);
                                isCountDownStarted = false;
                            } else {
                                if (start) {
                                    stopRecording();
                                }
                            }

                        }


                    }
                }
            }


            getActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    faceMatchCallback.onEnvironmentalConditionsChange(
                            environmentalConditions.checkConditions(
                                    brightness, environmentalConditions
                            ),
                            sendingFlags.isEmpty() ? MotionType.NO_DETECT : sendingFlags.size() > 5 ? MotionType.SENDING : MotionType.HOLD_YOUR_HAND,
                            !start && areAllEventsDone() ? FaceEvents.Good : faceEvent, zoom,faces(),isRectFInsideTheScreen
                    );
                }
            });
        }

    }

    @Override
    public void onMessageReceived(@NonNull String eventName, @NonNull BaseResponseDataModel BaseResponseDataModel) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    highQualityBitmaps.clear();
                    motionRectF.clear();
                    sendingFlags.clear();
                    sendingFlagsZoom.clear();
                    livenessCheckArray.clear();
                    BugsnagObject.INSTANCE.logInfo("Face match done with event  : " + eventName + BaseResponseDataModel.getResponse(),configModel);
                    if (eventName.equals(HubConnectionTargets.ON_COMPLETE)) {
                        cancelActiveLivenessTimeout();
                        boolean callbackFired = false;   // true once onComplete has been handed off
                        try {
                            FaceExtractedModel faceExtractedModel = FaceExtractedModel.Companion.fromJsonString(BaseResponseDataModel.getResponse());
                            FaceResponseModel faceResponseModel = new FaceResponseModel(
                                    BaseResponseDataModel.getDestinationEndpoint(),
                                    faceExtractedModel,
                                    BaseResponseDataModel.getError(),
                                    BaseResponseDataModel.getSuccess()
                            );
                            start = false;
                            callbackFired = true;
                            faceMatchCallback.onComplete(faceResponseModel);
                        } catch (Exception e) {
                            if (!callbackFired) {
                                try {
                                    start = true;
                                    BaseResponseDataModel.setError(EventsErrorMessages.OnRetryFaceMessage);
                                    faceMatchCallback.onRetry(BaseResponseDataModel);
                                } catch (Exception retryError) {
                                    Log.e("FaceMatch", "onRetry after crash also failed", retryError);
                                }
                            }
                        }
                    } else if(eventName.equals(HubConnectionTargets.ON_RETRY)){
                        retryCount++;
                        start = true;
                        BaseResponseDataModel.setError(EventsErrorMessages.OnRetryFaceMessage);
                        faceMatchCallback.onRetry(BaseResponseDataModel);

                    } else if(eventName.equals(HubConnectionTargets.ON_LIVENESS_UPDATE)){
                        livnessRetryCount++;
                        start = true;
                        BaseResponseDataModel.setError(EventsErrorMessages.OnLivenessFaceUpdateMessage);
                        faceMatchCallback.onLivenessUpdate(BaseResponseDataModel);
                        if (livnessRetryCount ==  environmentalConditions.getFaceLivenessRetryCount()){
                            livnessRetryCount = 0;
                            environmentalConditions.setActiveLivenessCheckCount(2);
                            environmentalConditions.setActiveLiveType(ActiveLiveType.Actions);
                            performLivenessFace = true;
                            startActiveLiveCheck = true;
                            setEnvironmentalConditions(environmentalConditions);
                            fillCompletionMap();
                            enableActiveLive(true);
                            resetActiveLive();
                            performPassiveLivenessFace = false;
                            performPassiveLivenessFaceChanged = true;
                            localLivenessLimit = 0;

                            // Active liveness just switched on: drop any old timeout so a
                            // fresh one (activeLivenessTimeoutMs) is armed on the next frame.
                            cancelActiveLivenessTimeout();
                        }
                    } else
                        start = eventName.equals(HubConnectionTargets.ON_ERROR) || eventName.equals(HubConnectionTargets.ON_UPLOAD_FAILED) ;
                    switch (eventName) {
                        case HubConnectionTargets.ON_ERROR:
                            faceMatchCallback.onError(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_CLIP_PREPARATION_COMPLETE:
                            faceMatchCallback.onClipPreparationComplete(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_STATUS_UPDATE:
                            faceMatchCallback.onStatusUpdated(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_UPDATE:
                            faceMatchCallback.onUpdated(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_CARD_DETECTED:
                            faceMatchCallback.onCardDetected(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_MRZ_EXTRACTED:
                            faceMatchCallback.onMrzExtracted(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_MRZ_DETECTED:
                            faceMatchCallback.onMrzDetected(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_NO_MRZ_EXTRACTED:
                            faceMatchCallback.onNoMrzDetected(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_FACE_DETECTED:
                            faceMatchCallback.onFaceDetected(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_NO_FACE_DETECTED:
                            faceMatchCallback.onNoFaceDetected(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_FACE_EXTRACTED:
                            faceMatchCallback.onFaceExtracted(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_QUALITY_CHECK_AVAILABLE:
                            faceMatchCallback.onQualityCheckAvailable(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_DOCUMENT_CAPTURED:
                            faceMatchCallback.onDocumentCaptured(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_DOCUMENT_CROPPED:
                            faceMatchCallback.onDocumentCropped(BaseResponseDataModel);
                            break;
                        case HubConnectionTargets.ON_UPLOAD_FAILED:
                            faceMatchCallback.onUploadFailed(BaseResponseDataModel);
                            break;
                        default:

                    }
                }
            });
        }

    }


    public boolean hasFace() {
        return faces() == 1;
    }

    public int faces() {
        int faces = 0;
        for (Classifier.Recognition item : results) {
            if (item.getDetectedClass() == 1 && environmentalConditions.isPredictionValid(item.getConfidence())) {
                faces = faces+1;
            }
        }
        return faces;
    }

    @Override
    protected void onStopRecordVideo() {
        if (getActivity() != null) {
            getActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    start = false;
                    faceMatchCallback.onSend();

                }
            });
        }
        videoCounter = videoCounter + 1;
        clips = new ArrayList<>();
        createByteArray.execute(() -> {
            BugsnagObject.INSTANCE.logInfo("Face match started : perform passive liveness face : " + performPassiveLivenessFace.toString(),configModel);
            if (performPassiveLivenessFace) {
                runLivenessCheck();
                int middleIndex = clips.size() / 2;
                BugsnagObject.INSTANCE.logInfo("Face match started : clips size : " + clips.size(),configModel);
                if (!clips.isEmpty()) {
                    remoteProcessing.starProcessingFace(
                            HubConnectionFunctions.INSTANCE.etHubConnectionFunction(BlockType.FACE_MATCH),
                            configModel,
                            stepId,
                            clips.get(middleIndex),
                            clips,
                            ImageUtils.base64ToByteArray(this.secondImage),
                            performPassiveLivenessFace,
                            livnessRetryCount,
                            true,
                            false,
                            "ConnectionId"
                    );
                } else {
                    BugsnagObject.INSTANCE.logInfo("Face match done with error clips  : ",configModel);
                    start = true;
                    faceMatchCallback.onRetry(new BaseResponseDataModel(
                            HubConnectionTargets.ON_RETRY,
                            "Please hold your hand",
                            EventsErrorMessages.OnRetryFaceMessage,
                            false,
                            "",
                            null

                    ));
                }

            } else {
                int middleIndex = highQualityBitmaps.size() / 2;
                BugsnagObject.INSTANCE.logInfo("Face match started : clips size : " + clips.size(),configModel);
                remoteProcessing.starProcessingFace(
                        HubConnectionFunctions.INSTANCE.etHubConnectionFunction(BlockType.FACE_MATCH),
                        configModel,
                        stepId,
                        performPassiveLivenessFaceChanged == true ? ImageUtils.convertBitmapToByteArray(imageDuringActiveLiveness, BlockType.FACE_MATCH, getActivity()) : ImageUtils.convertBitmapToByteArray(highQualityBitmaps.get(middleIndex), BlockType.FACE_MATCH, getActivity()),
                        new ArrayList<>(),
                        ImageUtils.base64ToByteArray(this.secondImage),
                        performPassiveLivenessFace,
                        livnessRetryCount,
                        true,
                        false,
                        "ConnectionId"
                );
            }

        });

        // remoteProcessing.uploadVideo(videoCounter, video, configModel, faceMatch);
    }

    private void runLivenessCheck() {
        ParallelImageProcessing processor = new ParallelImageProcessing();
        clips = processor.processClipsToByteArrayInParallel(livenessCheckArray, getActivity());
    }

    public void stopScanning() {
        cancelActiveLivenessTimeout();
        closeCamera();
    }


    private void fillCompletionMap() {
        start = false;
        eventCompletionList = new ArrayList<>();
        for (ActiveLiveEvents event : getRandomEvents(environmentalConditions.getActiveLiveType(), environmentalConditions.getActiveLivenessCheckCount())) {
            if (event == ActiveLiveEvents.PitchUp) {
                eventCompletionList.add(new FaceEventStatus(FaceEvents.PitchUp, false));
            }
            if (event == ActiveLiveEvents.PitchDown) {
                eventCompletionList.add(new FaceEventStatus(FaceEvents.PitchDown, false));
            }
            if (event == ActiveLiveEvents.YawRight) {
                eventCompletionList.add(new FaceEventStatus(FaceEvents.YawRight, false));
            }
            if (event == ActiveLiveEvents.YawLeft) {
                eventCompletionList.add(new FaceEventStatus(FaceEvents.YawLeft, false));
            }
            if (event == ActiveLiveEvents.WinkLeft) {
                eventCompletionList.add(new FaceEventStatus(FaceEvents.WinkLeft, false));
            }
            if (event == ActiveLiveEvents.WinkRight) {
                eventCompletionList.add(new FaceEventStatus(FaceEvents.WinkRight, false));
            }
            if (event == ActiveLiveEvents.BLINK) {
                eventCompletionList.add(new FaceEventStatus(FaceEvents.BLINK, false));
            }
        }

    }

    private void isSpecificItemFlagEqualToActions(
            FaceEvents targetEvent) {
        for (FaceEventStatus status : eventCompletionList) {
            if (!status.isCompleted()) {
                if (status.getEvent() == targetEvent) {
                    status.setCompleted(true);
                    successActiveLive();
                } else {
                    if (targetEvent != FaceEvents.NO_DETECT &&
                            targetEvent != FaceEvents.Good &&
                            targetEvent != FaceEvents.RollRight &&
                            targetEvent != FaceEvents.RollLeft &&
                            targetEvent != FaceEvents.WinkLeft &&
                            targetEvent != FaceEvents.WinkRight &&
                            targetEvent != FaceEvents.BLINK
                    ) {
                        resetActiveLive();
                    }
                }
                break;
            }
        }

    }

    private void isSpecificItemFlagEqualToWinkAndBLINK(
            FaceEvents targetEvent) {

        for (FaceEventStatus status : eventCompletionList) {
            if (!status.isCompleted()) {
                if (status.getEvent() == targetEvent) {
                    status.setCompleted(true);
                    successActiveLive();
                } else {
                    if (targetEvent != FaceEvents.NO_DETECT &&
                            targetEvent != FaceEvents.Good &&
                            targetEvent != FaceEvents.RollRight &&
                            targetEvent != FaceEvents.RollLeft &&
                            targetEvent != FaceEvents.PitchDown &&
                            targetEvent != FaceEvents.PitchUp &&
                            targetEvent != FaceEvents.YawLeft &&
                            targetEvent != FaceEvents.YawRight
                    ) {
                        resetActiveLive();
                    }
                }
                break;
            }
        }
    }

    private void successActiveLive() {
        if (startActiveLiveCheck) {
            if (activeLiveTimer != null) {
                activeLiveTimer.cancel();
            }
            audioPlayer.playAudio(ConstantsValues.AudioFaceSuccess);
            startActiveLiveCheck = false;
            showSuccessLiveCheck();
            if (areAllEventsDone()) {
                // All moves completed in time: no timeout needed
                cancelActiveLivenessTimeout();
                start = true;
                enableActiveLive(false);
            } else {
                activeLiveTimer = new CountDownTimer(3000, 1000) {
                    @Override
                    public void onTick(long millisUntilFinished) {
                    }

                    @Override
                    public void onFinish() {
                        hasMoved = true;
                        startActiveLiveCheck = true;
                    }
                };
                activeLiveTimer.start();
            }
        }
    }

    private void resetActiveLive() {
        if (startActiveLiveCheck) {
            if (activeLiveTimer != null) {
                activeLiveTimer.cancel();
            }
            if (audioPlayer != null) {
                audioPlayer.playAudio(ConstantsValues.AudioWrong);
            }
            startActiveLiveCheck = false;
            showErrorLiveCheck();

            // Wrong move: start the timeout if it is not running yet,
            // but never restart it. When it expires -> deliverTimeoutRetry(...).
            if (!activeLivenessTimeoutArmed && !timeoutUploadInFlight) {
                startActiveLivenessTimeout();
            }
            activeLiveTimer = new CountDownTimer(3000, 1000) {
                @Override
                public void onTick(long millisUntilFinished) {
                }

                @Override
                public void onFinish() {
                    fillCompletionMap();
                    hasMoved = true;
                    startActiveLiveCheck = true;
                }
            };
            activeLiveTimer.start();
        }

    }


    private void nextMove() {
        startActiveLiveCheck = false;
        if (activeLiveTimer != null) {
            activeLiveTimer.cancel();
        }
        if (getActivity() != null) {
            getActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    for (FaceEventStatus status : eventCompletionList) {
                        if (!status.isCompleted()) {
                            if (status.getEvent() == FaceEvents.PitchUp) {
                                faceMatchCallback.onCurrentLiveMoveChange(ActiveLiveEvents.PitchUp);
                            }
                            if (status.getEvent() == FaceEvents.PitchDown) {
                                faceMatchCallback.onCurrentLiveMoveChange(ActiveLiveEvents.PitchDown);
                            }
                            if (status.getEvent() == FaceEvents.YawRight) {
                                faceMatchCallback.onCurrentLiveMoveChange(ActiveLiveEvents.YawRight);
                            }
                            if (status.getEvent() == FaceEvents.YawLeft) {
                                faceMatchCallback.onCurrentLiveMoveChange(ActiveLiveEvents.YawLeft);
                            }
                            if (status.getEvent() == FaceEvents.WinkLeft) {
                                faceMatchCallback.onCurrentLiveMoveChange(ActiveLiveEvents.WinkLeft);
                            }
                            if (status.getEvent() == FaceEvents.WinkRight) {
                                faceMatchCallback.onCurrentLiveMoveChange(ActiveLiveEvents.WinkRight);
                            }
                            if (status.getEvent() == FaceEvents.BLINK) {
                                faceMatchCallback.onCurrentLiveMoveChange(ActiveLiveEvents.BLINK);
                            }
                            setActiveLiveMove(status.getEvent());
                            break;
                        }
                    }

                    activeLiveTimer = new CountDownTimer(4000, 1000) {
                        @Override
                        public void onTick(long millisUntilFinished) {
                        }

                        @Override
                        public void onFinish() {
                            startActiveLiveCheck = true;
                        }
                    };
                    activeLiveTimer.start();
                }
            });
        }

    }

    private boolean areAllEventsDone() {
        return eventCompletionList.stream().allMatch(FaceEventStatus::isCompleted);
    }

    // =====================================================================
    // Active liveness timeout (activeLivenessTimeoutMs, default 30 s)
    // -> upload last face -> onRetry(ImageUrl)
    // The timeout is started once per active liveness session and is NOT
    // restarted by wrong moves (showErrorLiveCheck).
    // =====================================================================

    private boolean isActiveLivenessRunning() {
        return performLivenessFace != null && performLivenessFace
                && environmentalConditions.getActiveLiveType() != ActiveLiveType.NONE
                && environmentalConditions.getActiveLivenessCheckCount() != 0
                && !eventCompletionList.isEmpty()
                && !areAllEventsDone();
    }

    private void startActiveLivenessTimeout() {
        final long timeoutMs = activeLivenessTimeoutMs;
        activeLivenessTimeoutHandler.removeCallbacks(activeLivenessTimeoutRunnable);
        activeLivenessTimeoutArmed = true;
        activeLivenessTimeoutHandler.postDelayed(activeLivenessTimeoutRunnable, timeoutMs);
        BugsnagObject.INSTANCE.logInfo("Active liveness timeout started (" + timeoutMs + " ms)", configModel);
    }

    private void cancelActiveLivenessTimeout() {
        activeLivenessTimeoutHandler.removeCallbacks(activeLivenessTimeoutRunnable);
        activeLivenessTimeoutArmed = false;
    }

    /** Runs on the main thread after activeLivenessTimeoutMs of unfinished active liveness. */
    private void onActiveLivenessTimeout() {
        activeLivenessTimeoutArmed = false;
        if (getActivity() == null || !isAdded() || faceMatchCallback == null) {
            return;
        }
        if (!isActiveLivenessRunning() || timeoutUploadInFlight) {
            return;
        }

        BugsnagObject.INSTANCE.logInfo("Active liveness timed out: uploading last face image", configModel);
        timeoutUploadInFlight = true;

        final Bitmap faceBitmap = pickTimeoutFaceBitmap();
        if (faceBitmap == null) {
            Log.w(faceMatch, "Active liveness timeout: no face image available, retrying without upload");
            deliverTimeoutRetry(null);
            return;
        }

        final android.app.Activity activity = getActivity();
        createByteArray.execute(() -> {
            byte[] imageBytes = null;
            try {
                imageBytes = ImageUtils.convertBitmapToByteArray(faceBitmap, BlockType.FACE_MATCH, activity);
            } catch (Exception e) {
                Log.e(faceMatch, "Could not convert face image", e);
            }
            if (imageBytes == null || imageBytes.length == 0) {
                deliverTimeoutRetry(null);
                return;
            }
            uploadFaceImage(imageBytes);
        });
    }

    /** lastFaceBitmap = middle frame of highQualityBitmaps (kept even after the list is cleared). */
    private Bitmap pickTimeoutFaceBitmap() {
        Bitmap chosen = lastFaceBitmap;
        return (chosen != null && !chosen.isRecycled()) ? chosen : null;
    }

    /** Writes the bitmap to cache and uploads it. Always ends in deliverTimeoutRetry(...). */
    private void uploadFaceImage(byte[] imageBytes) {
        final File image = createTimestampedTempFile(imageBytes);
        if (image == null) {
            Log.w(faceMatch, "Could not write the face image to cache: skipping upload");
            BugsnagObject.INSTANCE.logInfo("Active liveness timeout: could not write face image to cache", configModel);
            deliverTimeoutRetry(null);
            return;
        }
        final String fileName = image.getName();
        Log.d(faceMatch, "Uploading face image: " + fileName + " (" + image.length() + " bytes)");

        final Call<ResponseBody> call;
        try {
            RequestBody fileRequestBody = RequestBody.create(image, (MediaType) null);
            MultipartBody.Part filePart = MultipartBody.Part.createFormData("asset", fileName, fileRequestBody);
            String path = URLEncoder.encode(
                    configModel.getTenantIdentifier() + "/" + configModel.getBlockIdentifier() + "/" + configModel.getInstanceId() + "/" + fileName,
                    "UTF-8");
            call = RemoteClient.INSTANCE.getRemoteBlobStorageService().uploadImageFile(
                    apiKey,
                    configModel.getTenantIdentifier(),
                    configModel.getBlockIdentifier(),
                    configModel.getInstanceId(),
                    "text/plain",
                    path,
                    filePart
            );
        } catch (Exception e) {
            Log.e(faceMatch, "Could not prepare face upload", e);
            BugsnagObject.INSTANCE.logInfo("Active liveness timeout: could not prepare face upload: " + e.getMessage(), configModel);
            image.delete();
            deliverTimeoutRetry(null);
            return;
        }

        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(@NonNull Call<ResponseBody> call, @NonNull Response<ResponseBody> response) {
                String uploadedUrl = null;
                Log.d(faceMatch, "Face upload response: HTTP " + response.code());
                if (response.isSuccessful()) {
                    ResponseBody body = response.body();
                    if (body != null) {
                        try {
                            JSONObject json = new JSONObject(body.string());
                            uploadedUrl = json.getString("url");
                            Log.d(faceMatch, "Face uploaded");
                        } catch (Exception e) {
                            Log.e(faceMatch, "Face upload response could not be parsed", e);
                            BugsnagObject.INSTANCE.logInfo("Face upload response could not be parsed (HTTP " + response.code() + ")", configModel);
                        }
                    } else {
                        Log.w(faceMatch, "Face upload succeeded but the body is empty");
                        BugsnagObject.INSTANCE.logInfo("Face upload succeeded (HTTP " + response.code() + ") but the body is empty", configModel);
                    }
                } else {
                    String errorBody = null;
                    try {
                        ResponseBody eb = response.errorBody();
                        if (eb != null) {
                            errorBody = eb.string();
                            if (errorBody.length() > 500) errorBody = errorBody.substring(0, 500);
                        }
                    } catch (Exception ignored) {
                    }
                    Log.w(faceMatch, "Face upload failed: HTTP " + response.code() + " " + response.message());
                    BugsnagObject.INSTANCE.logInfo("Face upload failed: HTTP " + response.code() + " " + response.message() + ", body=" + errorBody, configModel);
                }
                image.delete();
                deliverTimeoutRetry(uploadedUrl);
            }

            @Override
            public void onFailure(@NonNull Call<ResponseBody> call, @NonNull Throwable t) {
                Log.e(faceMatch, "Face upload network failure", t);
                BugsnagObject.INSTANCE.logInfo("Face upload network failure: " + t.getMessage(), configModel);
                image.delete();
                deliverTimeoutRetry(null);
            }
        });
    }

    private File createTimestampedTempFile(byte[] imageBytes) {
        if (getActivity() == null) return null;
        File file = new File(getActivity().getCacheDir(), "face_" + System.currentTimeMillis() + ".jpg");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(imageBytes);
            out.flush();
            return file;
        } catch (Exception e) {
            Log.e(faceMatch, "Could not write face image", e);
            file.delete();
            return null;
        }
    }

    /** Sends onRetry with {"ImageUrl": "<url>"} on the main thread. */
    private void deliverTimeoutRetry(String imageUrl) {
        activeLivenessTimeoutHandler.post(() -> {
            timeoutUploadInFlight = false;
            if (getActivity() == null || !isAdded() || faceMatchCallback == null) {
                return;
            }

            String responseJson;
            try {
                JSONObject json = new JSONObject();
                json.put("ImageUrl", imageUrl != null ? imageUrl : "");
                responseJson = json.toString();
            } catch (Exception e) {
                responseJson = "{\"ImageUrl\":\"\"}";
            }

            // Back to the normal server flow (capture -> send -> onLivenessUpdate ...)
            stopLocalActiveLiveness();

            BaseResponseDataModel baseResponseDataModel = new BaseResponseDataModel(
                    HubConnectionTargets.ON_ERROR,
                    responseJson,
                    EventsErrorMessages.OnErrorMessage,
                    false,
                    "",
                    null
            );
            faceMatchCallback.onRetry(baseResponseDataModel);
        });
    }

    /**
     * Turns the local active liveness off and restores the original passive flow,
     * so the next capture is sent to the server and ON_LIVENESS_UPDATE / ON_RETRY /
     * ON_COMPLETE drive everything again. After getFaceLivenessRetryCount() liveness
     * failures the ON_LIVENESS_UPDATE branch switches to active liveness again.
     */
    private void stopLocalActiveLiveness() {
        // timers
        cancelActiveLivenessTimeout();
        if (activeLiveTimer != null) {
            // a pending resetActiveLive() timer would call fillCompletionMap() and set start = false
            activeLiveTimer.cancel();
            activeLiveTimer = null;
        }

        // active liveness off
        performLivenessFace = false;
        startActiveLiveCheck = false;
        hasMoved = true;
        eventCompletionList = new ArrayList<>();   // areAllEventsDone() == true, no re-arm
        enableActiveLive(false);

        // passive liveness back to the step config
        performPassiveLivenessFaceChanged = false;
        imageDuringActiveLiveness = null;
        performPassiveLivenessFace = originalPerformPassiveLivenessFace != null ? originalPerformPassiveLivenessFace : false;
        localLivenessLimit = performPassiveLivenessFace ? 12 : 0;

        // counters
        retryCount = 0;
        livnessRetryCount = 0;

        // fresh capture
        highQualityBitmaps.clear();
        livenessCheckArray.clear();
        motionRectF.clear();
        sendingFlags.clear();
        sendingFlagsZoom.clear();
        lastFaceBitmap = null;
        faceEvent = FaceEvents.NO_DETECT;
        isCountDownStarted = true;
        start = true;
    }

    @Override
    public void onPause() {
        BugsnagObject.INSTANCE.pauseSession();
        super.onPause();
    }

    @Override
    public void onResume() {
        BugsnagObject.INSTANCE.resumeSession();
        super.onResume();
    }

    @Override
    public synchronized void onDestroy() {
        BugsnagObject.INSTANCE.pauseSession();
        cancelActiveLivenessTimeout();
        super.onDestroy();
        if (this.createByteArray != null) {
            this.createByteArray.shutdown();
        }
        if (audioPlayer != null) {
            audioPlayer.stopAudio();
        }
        if (faceQualityCheck != null) {
            faceQualityCheck.stop();
        }
    }

    @Override
    public void onUploadProgress(int progress) {
        faceMatchCallback.onUploadingProgress(progress);

    }
}