package com.disasterconnect.data.remote.api

import com.disasterconnect.data.remote.dto.AnnouncementListDto
import com.disasterconnect.data.remote.dto.CreateReportRequestDto
import com.disasterconnect.data.remote.dto.DeviceTokenRequestDto
import com.disasterconnect.data.remote.dto.DeviceTokenResponseDto
import com.disasterconnect.data.remote.dto.FacilityListDto
import com.disasterconnect.data.remote.dto.NearbyFacilityListDto
import com.disasterconnect.data.remote.dto.ReportDetailDto
import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.remote.dto.ReportListDto
import com.disasterconnect.data.remote.dto.SyncReportsRequestDto
import com.disasterconnect.data.remote.dto.SyncReportsResponseDto
import com.disasterconnect.data.remote.dto.UpdateMeRequestDto
import com.disasterconnect.data.remote.dto.UploadImagesResponseDto
import com.disasterconnect.data.remote.dto.UserDto
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface DisasterConnectApi {
    @GET("users/me")
    suspend fun getMe(): UserDto

    @PUT("users/me")
    suspend fun updateMe(@Body request: UpdateMeRequestDto): UserDto

    @POST("users/me/device-token")
    suspend fun registerDeviceToken(@Body request: DeviceTokenRequestDto): DeviceTokenResponseDto

    @POST("reports")
    suspend fun createReport(@Body request: CreateReportRequestDto): Response<ReportDto>

    @POST("sync/reports")
    suspend fun syncReports(@Body request: SyncReportsRequestDto): Response<SyncReportsResponseDto>

    @Multipart
    @POST("reports/{id}/images")
    suspend fun uploadReportImages(
        @Path("id") id: String,
        @Part images: List<MultipartBody.Part>
    ): UploadImagesResponseDto

    @GET("reports/mine")
    suspend fun getMyReports(
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): ReportListDto

    @GET("reports/{id}")
    suspend fun getReportDetail(@Path("id") id: String): ReportDetailDto

    @GET("facilities")
    suspend fun getFacilities(
        @Query("type") type: String? = null,
        @Query("active_only") activeOnly: Boolean = true,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): FacilityListDto

    @GET("facilities/nearby")
    suspend fun getNearbyFacilities(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("radius_km") radiusKm: Double = 25.0,
        @Query("type") type: String? = null,
        @Query("limit") limit: Int = 50
    ): NearbyFacilityListDto

    @GET("announcements")
    suspend fun getAnnouncements(
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): AnnouncementListDto
}
