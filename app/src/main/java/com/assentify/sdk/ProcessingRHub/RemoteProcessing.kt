package com.assentify.sdk.Core.Constants

import com.assentify.sdk.ApiKeyObject
import com.assentify.sdk.Models.BaseResponseDataModel
import com.assentify.sdk.Models.parseDataToBaseResponseDataModel
import com.assentify.sdk.ProcessingRHub.ProgressRequestBody
import com.assentify.sdk.ProcessingRHub.RemoteProcessingCallback
import com.assentify.sdk.RemoteClient.Models.ConfigModel
import com.assentify.sdk.RemoteClient.RemoteClient
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.net.URLEncoder
import java.util.UUID

class RemoteProcessing {

    private var callback: RemoteProcessingCallback? = null

    fun setCallback(callback: RemoteProcessingCallback) {
        this.callback = callback
    }


    fun starQrProcessing(
        url: String,
        byteArrayImage: ByteArray,
        appConfiguration: ConfigModel,
        templatesByCountry: List<String>,
        connectionId: String,
        stepId: String,
        metadata: String,
        isManualCapture : Boolean,
        isAutoCapture : Boolean,
    ) {
        val templateIds = templatesByCountry.map {
            it.toRequestBody("text/plain".toMediaTypeOrNull())
        }

        val traceIdentifier = UUID.randomUUID().toString()
        val call = RemoteClient.remoteWidgetsService.starQrProcessing(
            url,
            stepId,
            appConfiguration.blockIdentifier,
            appConfiguration.flowIdentifier,
            appConfiguration.flowInstanceId,
            appConfiguration.instanceHash,
            appConfiguration.instanceId,
            appConfiguration.tenantIdentifier,
            appConfiguration.tenantIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            appConfiguration.blockIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            appConfiguration.instanceId.toRequestBody("text/plain".toMediaTypeOrNull()),
            templateIds,
            "true"
                .toRequestBody("text/plain".toMediaTypeOrNull()),
            byteArrayToPart(
                byteArray = byteArrayImage,
                partName = "Image",
                fileName = "image.jpg",
                mimeType = "image/jpeg"
            ){ sent, total, done ->
                val pct = if (total > 0) ((sent * 100) / total).toInt() else -1
                callback!!.onUploadProgress(pct);
            },
            connectionId.toRequestBody("text/plain".toMediaTypeOrNull()),
            metadata.toRequestBody("text/plain".toMediaTypeOrNull()),
            traceIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            isManualCapture.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            isAutoCapture.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
        )
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {

                if (response.isSuccessful) {
                    val responseBody = response.body()?.string() ?: ""
                    val baseResponseDataModel = parseDataToBaseResponseDataModel(responseBody)
                    callback!!.onMessageReceived(
                        baseResponseDataModel.destinationEndpoint!!,
                        baseResponseDataModel
                    )

                }else {
                    val errorBodyString = response.errorBody()?.string()
                    callback!!.onMessageReceived(
                        HubConnectionTargets.ON_ERROR,
                        BaseResponseDataModel(
                            destinationEndpoint = HubConnectionTargets.ON_ERROR,
                            response = "",
                            error = EventsErrorMessages.OnErrorMessage,
                            success = false,
                            classifiedTemplate = "",
                            responseJsonObject =   null
                        )
                    );
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                callback!!.onMessageReceived(
                    HubConnectionTargets.ON_ERROR,
                    BaseResponseDataModel(
                        destinationEndpoint = HubConnectionTargets.ON_ERROR,
                        response = "",
                        error = EventsErrorMessages.OnErrorMessage,
                        success = false,
                        classifiedTemplate = "",
                        responseJsonObject =   null
                    )
                );
            }
        })


    }

    fun starProcessingIDs(
        url: String,
        byteArrayImage: ByteArray,
        appConfiguration: ConfigModel,
        templatesByCountry: List<String>,
        connectionId: String,
        clipsPath: String,
        checkForFace: Boolean,
        processMrz: Boolean,
        performLivenessDoc: Boolean,
        saveCapturedVideo: Boolean,
        storeCapturedDocument: Boolean,
        storeImageStream: Boolean,
        stepId: String,
        isManualCapture : Boolean,
        isAutoCapture : Boolean,
        tryNumber:Int,
        tag:String,
        processCivilExtractQrCode:Boolean,
    ) {

        val templateIds = templatesByCountry.map {
            it.toRequestBody("text/plain".toMediaTypeOrNull())
        }

        val tryCount  = tryNumber + 1;
        val traceIdentifier = UUID.randomUUID().toString()
        val call = RemoteClient.remoteWidgetsService.starProcessingIDs(
            url,
            stepId.ifEmpty { null },
            appConfiguration.blockIdentifier,
            appConfiguration.flowIdentifier,
            appConfiguration.flowInstanceId,
            appConfiguration.instanceHash,
            appConfiguration.instanceId,
            appConfiguration.tenantIdentifier,
            appConfiguration.tenantIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            appConfiguration.blockIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            appConfiguration.instanceId.toRequestBody("text/plain".toMediaTypeOrNull()),
            templateIds,
            performLivenessDoc.toString()
                .toRequestBody("text/plain".toMediaTypeOrNull()),
            processMrz.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            "false".toRequestBody("text/plain".toMediaTypeOrNull()), //  DisableDataExtraction
            storeImageStream.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            "false".toRequestBody("text/plain".toMediaTypeOrNull()), // isVideo
            clipsPath.toRequestBody("text/plain".toMediaTypeOrNull()),
            "true".toRequestBody("text/plain".toMediaTypeOrNull()), // isMobile
            byteArrayToPart(
                byteArray = byteArrayImage,
                partName = "Image",
                fileName = "image.jpg",
                mimeType = "image/jpeg"
            ){ sent, total, done ->
                val pct = if (total > 0) ((sent * 100) / total).toInt() else -1
                callback!!.onUploadProgress(pct);
            },
            checkForFace.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            connectionId.toRequestBody("text/plain".toMediaTypeOrNull()),
            saveCapturedVideo.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            storeCapturedDocument.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            traceIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            isManualCapture.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            isAutoCapture.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            tryCount.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            tag.toRequestBody("text/plain".toMediaTypeOrNull()),
            processCivilExtractQrCode.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            "false".toRequestBody("text/plain".toMediaTypeOrNull()), // RequireFaceExtraction
        )
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {

                if (response.isSuccessful) {
                    val responseBody = response.body()?.string() ?: ""
                    val baseResponseDataModel = parseDataToBaseResponseDataModel(responseBody)
                    callback!!.onMessageReceived(
                        baseResponseDataModel.destinationEndpoint!!,
                        baseResponseDataModel
                    )

                }else {
                    uploadFaceImage(byteArrayImage, appConfiguration) { url ->
                        callback?.onMessageReceived(
                            HubConnectionTargets.ON_ERROR,
                            BaseResponseDataModel(
                                destinationEndpoint = HubConnectionTargets.ON_ERROR,
                                response = imageUrlJson(url),
                                error = EventsErrorMessages.OnErrorMessage,
                                success = false,
                                classifiedTemplate = "",
                                responseJsonObject = null
                            )
                        )
                    }
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                uploadFaceImage(byteArrayImage, appConfiguration) { url ->
                    callback?.onMessageReceived(
                        HubConnectionTargets.ON_ERROR,
                        BaseResponseDataModel(
                            destinationEndpoint = HubConnectionTargets.ON_ERROR,
                            response = imageUrlJson(url),
                            error = EventsErrorMessages.OnErrorMessage,
                            success = false,
                            classifiedTemplate = "",
                            responseJsonObject = null
                        )
                    )
                }
            }
        })


    }

    fun starProcessingFace(
        url: String,
        appConfiguration: ConfigModel,
        stepId: String,
        selfieImage: ByteArray,
        livenessFrames:  List<ByteArray>,
        secondImage: ByteArray,
        isLivenessEnabled:Boolean,
        tryNumber:Int,
        isAutoCapture : Boolean,
        isManualCapture : Boolean,
        connectionId: String,
    ) {
        val completedUploads = mutableSetOf<Int>()

        var currentClip = 0;
        val tryCount  = tryNumber + 1;
        val traceIdentifier = UUID.randomUUID().toString()
        val call = RemoteClient.remoteWidgetsService.starProcessingFace(
            url,
            stepId,
            appConfiguration.blockIdentifier,
            appConfiguration.flowIdentifier,
            appConfiguration.flowInstanceId,
            appConfiguration.instanceHash,
            appConfiguration.instanceId,
            appConfiguration.tenantIdentifier,
            appConfiguration.tenantIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            appConfiguration.blockIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            appConfiguration.instanceId.toRequestBody("text/plain".toMediaTypeOrNull()),
            byteArrayToPart(
                byteArray = selfieImage,
                partName = "SelfieImage",
                fileName = "selfieImage.jpg",
                mimeType = "image/jpeg"
            ){ sent, total, done ->
                val pct = if (total > 0) ((sent * 100) / total).toInt() else -1
                if(isManualCapture){
                    if(!isLivenessEnabled){
                        callback!!.onUploadProgress(pct);
                    }
                }
                if(isAutoCapture){
                    if(!isLivenessEnabled){
                        callback!!.onUploadProgress(pct);

                    }
                }
            },
            byteArraysToParts(
                byteArrays = livenessFrames,
                partName = "livenessFrames",
                filePrefix = "frame",
                mimeType = "image/jpeg",
            ){ sent, total, done ->
                val pct = if (total > 0) ((sent * 100) / total).toInt() else -1

                if (isLivenessEnabled && done) {

                    val uploadId = total.hashCode()

                    if (!completedUploads.contains(uploadId)) {

                        completedUploads.add(uploadId)

                        currentClip += 1

                        val currentProgress = currentClip * 8.33333333

                        val safeProgress = currentProgress
                            .coerceAtMost(100.0)

                        callback?.onUploadProgress(safeProgress.toInt())
                    }
                }

            },
            traceIdentifier.toRequestBody("text/plain".toMediaTypeOrNull()),
            "true".toRequestBody("text/plain".toMediaTypeOrNull()), // isMobile
            byteArrayToPart(
                byteArray = secondImage,
                partName = "SecondImage",
                fileName = "selfieImage.jpg",
                mimeType = "image/jpeg"
            ){ sent, total, done ->
              //  val pct = if (total > 0) ((sent * 100) / total).toInt() else -1
              //  callback!!.onUploadProgress(pct);
            },
            isLivenessEnabled.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            tryCount.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            isAutoCapture.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            isManualCapture.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
            connectionId.toRequestBody("text/plain".toMediaTypeOrNull()),

        )
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {

                if (response.isSuccessful) {
                    val responseBody = response.body()?.string() ?: ""
                    val baseResponseDataModel = parseDataToBaseResponseDataModel(responseBody)
                    callback!!.onMessageReceived(
                        baseResponseDataModel.destinationEndpoint!!,
                        baseResponseDataModel
                    )

                }else {
                    uploadFaceImage(selfieImage, appConfiguration) { url ->
                        callback?.onMessageReceived(
                            HubConnectionTargets.ON_ERROR,
                            BaseResponseDataModel(
                                destinationEndpoint = HubConnectionTargets.ON_ERROR,
                                response = imageUrlJson(url),
                                error = EventsErrorMessages.OnErrorMessage,
                                success = false,
                                classifiedTemplate = "",
                                responseJsonObject = null
                            )
                        )
                    }
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                uploadFaceImage(selfieImage, appConfiguration) { url ->
                    callback?.onMessageReceived(
                        HubConnectionTargets.ON_ERROR,
                        BaseResponseDataModel(
                            destinationEndpoint = HubConnectionTargets.ON_ERROR,
                            response = imageUrlJson(url),
                            error = EventsErrorMessages.OnErrorMessage,
                            success = false,
                            classifiedTemplate = "",
                            responseJsonObject = null
                        )
                    )
                }
            }
        })


    }

    private fun uploadFaceImage(
        imageBytes: ByteArray,
        appConfiguration: ConfigModel,
        onDone: (String?) -> Unit,
    ) {
        val call = try {
            val fileName = "face_${System.currentTimeMillis()}.jpg"
            val filePart = MultipartBody.Part.createFormData(
                "asset", fileName, imageBytes.toRequestBody(null)
            )
            val path = URLEncoder.encode(
                "${appConfiguration.tenantIdentifier}/${appConfiguration.blockIdentifier}/${appConfiguration.instanceId}/$fileName",
                "UTF-8"
            )
            RemoteClient.remoteBlobStorageService.uploadImageFile(
                apiKey = ApiKeyObject.getApiKeyObject(),
                tenantId = appConfiguration.tenantIdentifier,
                blockId = appConfiguration.blockIdentifier,
                instanceId = appConfiguration.instanceId,
                filePath = path,
                asset = filePart,
            )
        } catch (e: Exception) {
            onDone(null)
            return
        }

        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                val url = try {
                    if (response.isSuccessful) {
                        response.body()?.string()?.let { JSONObject(it).getString("url") }
                    } else null
                } catch (e: Exception) {
                    null
                }
                onDone(url)
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                onDone(null)
            }
        })
    }

    private fun imageUrlJson(url: String?): String =
        try {
            JSONObject().put("ImageUrl", url ?: "").toString()
        } catch (e: Exception) {
            "{\"ImageUrl\":\"\"}"
        }

    private fun byteArrayToPart(
        byteArray: ByteArray,
        partName: String,
        fileName: String,
        mimeType: String,
        onProgress: (bytesWritten: Long, contentLength: Long, done: Boolean) -> Unit
    ): MultipartBody.Part {
        val requestBody = byteArray.toRequestBody(mimeType.toMediaTypeOrNull())
   //     val image =  Base64.encodeToString(byteArray, Base64.DEFAULT);
   //     Log.e("byteArrayToPart",image.toString())
        val progressBody = ProgressRequestBody(requestBody, onProgress)
        return MultipartBody.Part.createFormData(partName, fileName, progressBody)
    }

    private fun byteArraysToParts(
        byteArrays: List<ByteArray>,
        partName: String,
        filePrefix: String,
        mimeType: String,
        onProgress: (bytesWritten: Long, contentLength: Long, done: Boolean) -> Unit
    ): List<MultipartBody.Part> {
        return byteArrays.mapIndexed { index, byteArray ->
            val fileName = "${filePrefix}_${index}.jpg"
            val requestBody = byteArray.toRequestBody(mimeType.toMediaTypeOrNull())
            //     val image =  Base64.encodeToString(byteArray, Base64.DEFAULT);
            //     Log.e("byteArrayToPart",image.toString())
            val progressBody = ProgressRequestBody(requestBody, onProgress)
            MultipartBody.Part.createFormData(partName, fileName, progressBody)
        }
    }

}

