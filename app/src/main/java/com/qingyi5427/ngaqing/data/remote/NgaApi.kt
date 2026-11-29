package com.qingyi5427.ngaqing.data.remote

import com.qingyi5427.ngaqing.data.local.RequestPreferences
import okhttp3.ResponseBody
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Tag
import retrofit2.Response

interface NgaApi {
    @GET("app_api.php")
    suspend fun homeCategory(
        @Query("__lib") lib: String = "home",
        @Query("__act") act: String = "category",
        @Query("__output") output: Int = 8,
        @Tag session: RequestPreferences? = null
    ): String

    @Streaming
    @GET("read.php")
    suspend fun locatePost(
        @Query("pid") pid: String,
        @Query("to") redirect: Int = 1,
        @Tag session: RequestPreferences? = null
    ): Response<ResponseBody>

    @GET("thread.php")
    suspend fun threadList(
        @Query("fid") fid: String? = null,
        @Query("stid") stid: String? = null,
        @Query("page") page: Int = 1,
        @Query("__output") output: Int = 8,
        @Query("noprefix") noprefix: String = "",
        @Query("authorid") authorId: String? = null,
        @Query("recommend") recommend: Int? = null,
        @Query("order_by") orderBy: String? = null,
        @Query("user") user: Int? = null,
        @Query("favor") favor: Int? = null,
        @Tag session: RequestPreferences? = null
    ): String

    @GET("read.php")
    suspend fun read(
        @Query("tid") tid: String,
        @Query("page") page: Int = 1,
        @Query("__output") output: Int = 8,
        @Query("noprefix") noprefix: String = "",
        @Query("v2") v2: String = "",
        @Query("authorid") authorId: String? = null,
        @Tag session: RequestPreferences? = null
    ): String

    @FormUrlEncoded
    @POST("read.php")
    suspend fun readXml(
        @Query("tid") tid: String,
        @Query("page") page: Int,
        @Query("authorid") authorId: String?,
        @Query("lite") lite: String? = null,
        @Query("__output") output: Int? = null,
        @Query("__inchst") charset: String = "UTF8",
        @Field("access_uid") uid: String,
        @Field("access_token") token: String,
        @Tag session: RequestPreferences
    ): String

    @FormUrlEncoded
    @POST("thread.php")
    suspend fun searchTopics(
        @Query("key") key: String,
        @Query("fid") fid: String?,
        @Query("stid") stid: String?,
        @Query("page") page: Int,
        @Query("content") searchContent: Int? = null,
        @Query("lite") lite: String = "xml",
        @Query("__inchst") charset: String = "UTF8",
        @Field("access_uid") uid: String,
        @Field("access_token") token: String,
        @Tag session: RequestPreferences
    ): String

    /** 发回复：post.php?__lib=post&__act=reply */
    @FormUrlEncoded
    @POST("post.php")
    suspend fun reply(
        @Query("__lib") lib: String = "post",
        @Query("__act") act: String = "reply",
        @Query("__output") output: Int = 8,
        @Query("__inchst") inchst: String = "UTF8",
        @Field("fid") fid: String,
        @Field("tid") tid: String,
        @Field("content") content: String,
        @Field("step") step: Int = 1,
        @Tag session: RequestPreferences? = null
    ): String

    /** NGA 标准发布流程的最终提交；action 支持 new/reply/quote。 */
    @FormUrlEncoded
    @POST("post.php")
    suspend fun publish(
        @Query("action") action: String,
        @Query("fid") fid: String? = null,
        @Query("stid") stid: String? = null,
        @Query("tid") tid: String? = null,
        @Query("pid") pid: String? = null,
        @Query("__output") output: Int = 8,
        @Query("__inchst") inchst: String = "UTF8",
        @Field("step") step: Int = 2,
        @Field("post_subject") subject: String = "",
        @Field("post_content") content: String,
        @Tag session: RequestPreferences? = null
    ): String

    @GET("nuke.php")
    suspend fun notifications(
        @Query("__lib") lib: String = "noti",
        @Query("__act") act: String = "get_all",
        @Query("raw") raw: Int = 3,
        @Query("time_limit") since: Long = 0,
        @Query("__output") output: Int = 8,
        @Tag session: RequestPreferences? = null
    ): String

    @GET("nuke.php")
    suspend fun messages(
        @Query("__lib") lib: String = "message",
        @Query("__act") act: String = "message",
        @Query("act") action: String = "list",
        @Query("page") page: Int = 1,
        @Query("mid") messageId: String? = null,
        @Query("__output") output: Int = 8,
        @Tag session: RequestPreferences? = null
    ): String

    @GET("nuke.php")
    suspend fun userInfo(
        @Query("__lib") lib: String = "ucp",
        @Query("__act") act: String = "get",
        @Query("uid") uid: String,
        @Query("__output") output: Int = 8,
        @Tag session: RequestPreferences? = null
    ): String

    @GET("nuke.php")
    suspend fun userTopics(
        @Query("__lib") lib: String = "load_topic",
        @Query("__act") act: String = "load_topic_by_uid",
        @Query("uid") uid: String,
        @Query("page") page: Int = 1,
        @Query("__output") output: Int = 8,
        @Tag session: RequestPreferences? = null
    ): String

    @FormUrlEncoded
    @POST("nuke.php")
    suspend fun follow(
        @Query("__lib") lib: String = "follow_v2",
        @Query("__act") act: String = "follow",
        @Field("type") type: Int,
        @Field("id") id: String,
        @Query("__output") output: Int = 8,
        @Tag session: RequestPreferences? = null
    ): String

    @FormUrlEncoded
    @POST("nuke.php")
    suspend fun addServerFavorite(
        @Query("__lib") lib: String = "topic_favor_v2",
        @Query("__act") act: String = "add",
        @Field("folder") folder: String,
        @Field("tid") tid: String,
        @Field("pid") pid: String = "0",
        @Query("__output") output: Int = 8,
        @Tag session: RequestPreferences? = null
    ): String

    @POST("nuke.php")
    suspend fun listServerFavoriteFolders(
        @Query("__lib") lib: String = "topic_favor_v2",
        @Query("__act") act: String = "list_folder",
        @Query("page") page: Int = 1,
        @Query("__output") output: Int = 8,
        @Tag session: RequestPreferences? = null
    ): Response<String>

    @FormUrlEncoded
    @POST("nuke.php")
    suspend fun removeServerFavorite(
        @Query("__lib") lib: String = "topic_favor_v2",
        @Query("__act") act: String = "del",
        @Field("folder") folder: String,
        @Field("tidarray") tidArray: String,
        @Field("page") page: Int = 1,
        @Query("__output") output: Int = 3,
        @Tag session: RequestPreferences? = null
    ): String
}
