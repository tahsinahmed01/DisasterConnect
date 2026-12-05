package com.disasterconnect.data.remote.api

import com.disasterconnect.data.remote.dto.CreateReportRequestDto
import com.disasterconnect.data.remote.dto.ReportDetailDto
import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.remote.dto.ReportListDto
import com.disasterconnect.data.remote.dto.UpdateMeRequestDto
import com.disasterconnect.data.remote.dto.UserDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface DisasterConnectApi {
    @GET("users/me")
    suspend fun getMe(): UserDto

    @PUT("users/me")
    suspend fun updateMe(@Body request: UpdateMeRequestDto): UserDto

    @POST("reports")
    suspend fun createReport(@Body request: CreateReportRequestDto): Response<ReportDto>

    @GET("reports/mine")
    suspend fun getMyReports(
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): ReportListDto

    @GET("reports/{id}")
    suspend fun getReportDetail(@Path("id") id: String): ReportDetailDto
}
