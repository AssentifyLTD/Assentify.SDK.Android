package com.assentify.sdk.FaceMatch;

import static com.assentify.sdk.CheckEnvironment.DetectZoomKt.ZoomLimit;
import static com.assentify.sdk.Core.Constants.ConstantsValuesKt.getVideoPath;
import static com.assentify.sdk.Core.Constants.FaceEventsKt.getRandomEvents;

import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.assentify.sdk.CameraPreview;
import com.assentify.sdk.CheckEnvironment.DetectIfRectFInsideTheScreen;
import com.assentify.sdk.CheckEnvironment.DetectMotion;
import com.assentify.sdk.CheckEnvironment.DetectZoom;
import com.assentify.sdk.CheckEnvironment.ImageBrightnessChecker;
import com.assentify.sdk.Core.Constants.ActiveLiveEvents;
import com.assentify.sdk.Core.Constants.ActiveLiveType;
import com.assentify.sdk.Core.Constants.BlockType;
import com.assentify.sdk.Core.Constants.BrightnessEvents;
import com.assentify.sdk.Core.Constants.ConstantsValues;
import com.assentify.sdk.Core.Constants.EnvironmentalConditions;
import com.assentify.sdk.Core.Constants.EventsErrorMessages;
import com.assentify.sdk.Core.Constants.FaceEventStatus;
import com.assentify.sdk.Core.Constants.FaceEvents;
import com.assentify.sdk.Core.Constants.HubConnectionFunctions;
import com.assentify.sdk.Core.Constants.HubConnectionTargets;
import com.assentify.sdk.Core.Constants.MotionType;
import com.assentify.sdk.Core.Constants.RemoteProcessing;
import com.assentify.sdk.Core.Constants.ZoomType;
import com.assentify.sdk.Core.FileUtils.AssetsAudioPlayer;
import com.assentify.sdk.Core.FileUtils.ImageUtils;
import com.assentify.sdk.Models.BaseResponseDataModel;
import com.assentify.sdk.ProcessingRHub.RemoteProcessingCallback;
import com.assentify.sdk.RemoteClient.Models.ConfigModel;
import com.assentify.sdk.RemoteClient.Models.StepDefinitions;
import com.assentify.sdk.logging.BugsnagObject;
import com.assentify.sdk.tflite.Classifier;
import com.assentify.sdk.tflite.FaceQualityCheck.FaceEventCallback;
import com.assentify.sdk.tflite.FaceQualityCheck.FaceQualityCheck;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import kotlin.Pair;


public class FaceMatchManual extends CameraPreview implements RemoteProcessingCallback {


    private FaceMatchCallback faceMatchCallback;
    private EnvironmentalConditions environmentalConditions;
    private String secondImage = "";

    private RemoteProcessing remoteProcessing;
    private boolean start = true;
    private String apiKey = "";
    private List<? extends Classifier.Recognition> results = new ArrayList<>();


    Boolean performPassiveLivenessFace;
    Boolean saveCapturedVideo;
    Boolean storeImageStream;
    ConfigModel configModel;

    String stepId;

    int livnessRetryCount = 0;
    int retryCount = 0;

    private ExecutorService createBase64 = Executors.newSingleThreadExecutor();

    private String faceMatch = "FaceMatch";

    private Bitmap normalImage;

    List<byte[]> clips = new ArrayList<>();

    private List<Bitmap> livenessCheckArray = new ArrayList<>();

    private int localLivenessLimit;

    private long lastProcessedTime = 0L;

    private boolean startCollectingClips = false;

    public FaceMatchManual() {
    }

    public FaceMatchManual(ConfigModel configModel, EnvironmentalConditions environmentalConditions, String apiKey
    ) {
        this.apiKey = apiKey;
        this.environmentalConditions = environmentalConditions;
        frontCamera();
        this.configModel = configModel;
        setEnvironmentalConditions(this.environmentalConditions);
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
                    performPassiveLivenessFace = item.getCustomization().getPerformLivenessDetection();;
                }
                if (saveCapturedVideo == null) {
                    saveCapturedVideo = item.getCustomization().getSaveCapturedVideo();
                }
                if (storeImageStream == null) {
                    storeImageStream = item.getCustomization().getStoreImageStream();
                }

            }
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
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        manualCaptureUi((environmentalConditions.getHoldHandColor()), environmentalConditions.getEnableGuide());
        super.onViewCreated(view, savedInstanceState);
    }

    @Override
    protected void processManualImage(@NonNull Bitmap normalImage) {
        if (getActivity() != null) {
            BugsnagObject.INSTANCE.initialize(getActivity().getApplicationContext(), configModel);
        }
        if (startCollectingClips) {
            if (livenessCheckArray.size() < localLivenessLimit) {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            faceMatchCallback.onCollectingManualImages();
                        }
                    });
                }
                long currentTime = System.currentTimeMillis();
                if (currentTime - lastProcessedTime > ImageUtils.getDynamicDelay(getActivity())) {
                    livenessCheckArray.add(normalImage);
                    lastProcessedTime = currentTime;
                }
            }
            if (livenessCheckArray.size() == localLivenessLimit) {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            faceMatchCallback.onSend();
                        }
                    });
                }
                startCollectingClips = false;
                setRectFCustomColor(environmentalConditions.getHoldHandColor(), environmentalConditions.getEnableDetect(), environmentalConditions.getEnableGuide(), start);
                runLivenessCheck();
                int middleIndex = clips.size() / 2;
                createBase64.execute(() -> {
                    remoteProcessing.starProcessingFace(
                            HubConnectionFunctions.INSTANCE.etHubConnectionFunction(BlockType.FACE_MATCH),
                            configModel,
                            stepId,
                            clips.get(middleIndex),
                            clips,
                            ImageUtils.base64ToByteArray(this.secondImage),
                            performPassiveLivenessFace,
                            livnessRetryCount,
                            false,
                            true,
                            "ConnectionId"
                    );
                });

            }
        }


        this.normalImage = normalImage;
    }


    public void takePicture() {
        if (this.start) {
            this.results = detectCardAndFace(normalImage);
            if (hasFaceOrCard()) {
                if (performPassiveLivenessFace) {
                    startCollectingClips = true;
                } else {
                    if (getActivity() != null) {
                        getActivity().runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                faceMatchCallback.onSend();
                            }
                        });
                    }
                    start = false;
                    clips = new ArrayList<>();
                    setRectFCustomColor(environmentalConditions.getHoldHandColor(), environmentalConditions.getEnableDetect(), environmentalConditions.getEnableGuide(), start);
                    createBase64.execute(() -> {

                        remoteProcessing.starProcessingFace(
                                HubConnectionFunctions.INSTANCE.etHubConnectionFunction(BlockType.FACE_MATCH),
                                configModel,
                                stepId,
                                ImageUtils.convertBitmapToByteArray(normalImage, BlockType.FACE_MATCH, getActivity()),
                                new ArrayList<>(),
                                ImageUtils.base64ToByteArray(this.secondImage),
                                performPassiveLivenessFace,
                                livnessRetryCount,
                                false,
                                true,
                                "ConnectionId"
                        );

                    });
                }
            } else {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            livenessCheckArray.clear();
                            faceMatchCallback.onRetry(
                                    new BaseResponseDataModel(
                                            "onRetry",
                                            "",
                                            EventsErrorMessages.OnRetryFaceMessage,
                                            false, "", null
                                    ));
                        }
                    });
                }
            }
        }

    }


    @Override
    public void onMessageReceived(@NonNull String eventName, @NonNull BaseResponseDataModel BaseResponseDataModel) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    livenessCheckArray.clear();
                    BugsnagObject.INSTANCE.logInfo("Face match done with event  : " + eventName + BaseResponseDataModel.getResponse(), configModel);
                    if (eventName.equals(HubConnectionTargets.ON_COMPLETE)) {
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
                    } else if (eventName.equals(HubConnectionTargets.ON_RETRY)) {
                        retryCount++;
                        start = true;
                        manualCaptureUi((environmentalConditions.getHoldHandColor()), environmentalConditions.getEnableGuide());
                        BaseResponseDataModel.setError(EventsErrorMessages.OnRetryFaceMessage);
                        faceMatchCallback.onRetry(BaseResponseDataModel);

                    } else if (eventName.equals(HubConnectionTargets.ON_LIVENESS_UPDATE)) {
                        livnessRetryCount++;
                        start = true;
                        manualCaptureUi((environmentalConditions.getHoldHandColor()), environmentalConditions.getEnableGuide());
                        BaseResponseDataModel.setError(EventsErrorMessages.OnLivenessFaceUpdateMessage);
                        faceMatchCallback.onLivenessUpdate(BaseResponseDataModel);

                    } else {
                        start = eventName.equals(HubConnectionTargets.ON_ERROR) || eventName.equals(HubConnectionTargets.ON_UPLOAD_FAILED);
                        if (start) {
                            manualCaptureUi((environmentalConditions.getHoldHandColor()), environmentalConditions.getEnableGuide());
                        }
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

                }
            });
        }

    }


    public boolean hasFaceOrCard() {
        return hasFace();
    }

    public boolean hasFace() {
        boolean hasFace = false;
        for (Classifier.Recognition item : results) {
            if (item.getDetectedClass() == 1 && environmentalConditions.isPredictionValid(item.getConfidence())) {
                hasFace = true;
            }
        }
        return hasFace;
    }

    // TODO Later
    @Override
    protected void onStopRecordVideo() {
    }


    public void stopScanning() {
        closeCamera();
    }

    private void runLivenessCheck() {
        ParallelImageProcessing processor = new ParallelImageProcessing();
        clips = processor.processClipsToByteArrayInParallel(livenessCheckArray, getActivity());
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
        super.onDestroy();
        if (this.createBase64 != null) {
            this.createBase64.shutdown();
        }
    }

    @Override
    public void onUploadProgress(int progress) {
        faceMatchCallback.onUploadingProgress(progress);

    }
}
