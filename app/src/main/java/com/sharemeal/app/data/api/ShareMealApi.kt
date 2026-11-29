package com.sharemeal.app.data.api

import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ShareMealApi {

    @POST("auth/register")
    suspend fun register(@Body body: JsonObject): Response<ApiAuthResponse>

    @POST("auth/login")
    suspend fun login(@Body body: JsonObject): Response<ApiAuthResponse>

    @POST("auth/refresh")
    suspend fun refresh(@Body body: JsonObject): Response<ApiAuthResponse>

    @POST("auth/logout")
    suspend fun logout(@Body body: JsonObject): Response<JsonObject>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body body: JsonObject): Response<JsonObject>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body body: JsonObject): Response<JsonObject>

    @GET("auth/me")
    suspend fun getMe(): Response<AuthMeResponse>

    @PUT("users/me/profile")
    suspend fun updateProfile(@Body body: JsonObject): Response<JsonObject>

    @POST("donations")
    suspend fun createDonation(@Body body: JsonObject): Response<ApiDonationDto>

    @GET("donations/my")
    suspend fun getMyDonations(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20,
        @Query("status") status: String? = null
    ): Response<ApiPaginated<ApiDonationDto>>

    @GET("donations/{id}")
    suspend fun getDonation(@Path("id") id: String): Response<ApiDonationDto>

    @PUT("donations/{id}")
    suspend fun updateDonation(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiDonationDto>

    @DELETE("donations/{id}")
    suspend fun deleteDonation(@Path("id") id: String): Response<JsonObject>

    @PATCH("donations/{id}/cancel")
    suspend fun cancelDonation(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiDonationDto>

    @GET("donations/{id}/requests")
    suspend fun getDonationRequests(
        @Path("id") id: String,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20,
        @Query("status") status: String? = null
    ): Response<ApiPaginated<ApiRequestDto>>

    @POST("requests")
    suspend fun createRequest(@Body body: JsonObject): Response<ApiRequestDto>

    @GET("requests/my")
    suspend fun getMyRequests(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20,
        @Query("status") status: String? = null,
        @Query("roleContext") roleContext: String? = null
    ): Response<ApiPaginated<ApiRequestDto>>

    @GET("requests/{id}")
    suspend fun getRequest(@Path("id") id: String): Response<ApiRequestDto>

    @PATCH("requests/{id}/approve")
    suspend fun approveRequest(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiRequestDto>

    @PATCH("requests/{id}/reject")
    suspend fun rejectRequest(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiRequestDto>

    @PATCH("requests/{id}/cancel")
    suspend fun cancelRequest(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiRequestDto>

    @GET("ngos/profile")
    suspend fun getNgoProfile(): Response<ApiNgoProfileDto>

    @PUT("ngos/profile")
    suspend fun updateNgoProfile(@Body body: JsonObject): Response<ApiNgoProfileDto>

    @POST("ngos/verification")
    suspend fun submitVerification(@Body body: JsonObject): Response<ApiVerificationSnapshotDto>

    @GET("ngos/verification-status")
    suspend fun getVerificationStatus(): Response<ApiVerificationSnapshotDto>

    @GET("ngos/donations/nearby")
    suspend fun getNearbyDonations(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("radiusKm") radiusKm: Double,
        @Query("category") category: String? = null,
        @Query("classification") classification: String? = null,
        @Query("city") city: String? = null,
        @Query("maxDeadlineHours") maxDeadlineHours: Int? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20
    ): Response<ApiPaginated<ApiDonationDto>>

    @POST("pickups")
    suspend fun createPickup(@Body body: JsonObject): Response<ApiPickupDto>

    @GET("pickups/my")
    suspend fun getMyPickups(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20,
        @Query("status") status: String? = null,
        @Query("roleContext") roleContext: String? = null
    ): Response<ApiPaginated<ApiPickupDto>>

    @GET("pickups/{id}")
    suspend fun getPickup(@Path("id") id: String): Response<ApiPickupDto>

    @PATCH("pickups/{id}/schedule")
    suspend fun schedulePickup(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiPickupDto>

    @PATCH("pickups/{id}/confirm")
    suspend fun confirmPickup(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiPickupDto>

    @PATCH("pickups/{id}/collect")
    suspend fun collectPickup(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiPickupDto>

    @PATCH("pickups/{id}/complete")
    suspend fun completePickup(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiPickupDto>

    @PATCH("pickups/{id}/exception")
    suspend fun recordPickupException(
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiPickupDto>

    @POST("distributions")
    suspend fun createDistribution(@Body body: JsonObject): Response<ApiDistributionResponse>

    @POST("complaints")
    suspend fun createComplaint(@Body body: JsonObject): Response<ApiComplaintDto>

    @GET("complaints/my")
    suspend fun getMyComplaints(): Response<ApiPaginated<ApiComplaintDto>>

    @GET("complaints/{id}")
    suspend fun getComplaint(@Path("id") id: String): Response<ApiComplaintDto>

    @POST("admin/complaints/{id}/under-review")
    suspend fun markComplaintUnderReview(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiComplaintDto>

    @POST("admin/complaints/{id}/resolve")
    suspend fun resolveComplaint(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiComplaintDto>

    @POST("admin/complaints/{id}/dismiss")
    suspend fun dismissComplaint(
        @Header("Authorization") authorization: String,
        @Path("id") id: String,
        @Body body: JsonObject
    ): Response<ApiComplaintDto>

    @POST("admin/ngos/{userId}/approve")
    suspend fun approveNgo(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String,
        @Body body: JsonObject
    ): Response<JsonObject>

    @POST("admin/ngos/{userId}/reject")
    suspend fun rejectNgo(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String,
        @Body body: JsonObject
    ): Response<JsonObject>

    @POST("admin/ngos/{userId}/suspend")
    suspend fun suspendNgo(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String,
        @Body body: JsonObject
    ): Response<JsonObject>

    @POST("admin/ngos/{userId}/under-review")
    suspend fun markNgoUnderReview(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String,
        @Body body: JsonObject
    ): Response<JsonObject>

    @GET("admin/complaints")
    suspend fun getAdminComplaints(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20
    ): Response<JsonObject>

    @GET("admin/donations")
    suspend fun getAdminDonations(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20
    ): Response<JsonObject>

    @GET("admin/reports")
    suspend fun getAdminReports(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20
    ): Response<JsonObject>

    @GET("admin/audit-logs")
    suspend fun getAdminAuditLogs(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20
    ): Response<JsonObject>

    @GET("notifications")
    suspend fun getNotifications(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20,
        @Query("unreadOnly") unreadOnly: Boolean = false
    ): Response<ApiPaginated<ApiNotificationDto>>

    @PATCH("notifications/{id}/read")
    suspend fun markNotificationRead(@Path("id") id: String): Response<JsonObject>

    @POST("notifications/read-all")
    suspend fun markAllNotificationsRead(): Response<JsonObject>

    @GET("config/food-safety")
    suspend fun getFoodSafetyConfig(): Response<ApiFoodSafetyConfigDto>

    @Multipart
    @POST("uploads/image")
    suspend fun uploadImage(@Part("image") image: MultipartBody.Part): Response<ApiUploadDto>

    @GET("uploads/{storageKey}")
    suspend fun getUpload(@Path("storageKey") storageKey: String): Response<JsonObject>
}
