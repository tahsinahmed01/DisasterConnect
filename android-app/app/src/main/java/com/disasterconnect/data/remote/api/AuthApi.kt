package com.disasterconnect.data.remote.api

import com.disasterconnect.data.remote.dto.AuthTokensDto
import com.disasterconnect.data.remote.dto.LoginRequestDto
import com.disasterconnect.data.remote.dto.RefreshRequestDto
import com.disasterconnect.data.remote.dto.RegisterRequestDto
import com.disasterconnect.data.remote.dto.RegisterResponseDto
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface AuthApi {
    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequestDto): RegisterResponseDto

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequestDto): AuthTokensDto

    @POST("auth/refresh")
    fun refreshCall(@Body request: RefreshRequestDto): Call<AuthTokensDto>

    @POST("auth/logout")
    suspend fun logout(@Body request: RefreshRequestDto): Response<Unit>
}
