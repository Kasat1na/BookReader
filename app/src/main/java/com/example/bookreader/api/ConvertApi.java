package com.example.bookreader.api;



import okhttp3.MultipartBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;

public interface ConvertApi {
    @Multipart
    @POST("api/Convert/djvu-to-pdf")
    Call<ResponseBody> convertDjvuToPdf(@Part MultipartBody.Part file);

}

