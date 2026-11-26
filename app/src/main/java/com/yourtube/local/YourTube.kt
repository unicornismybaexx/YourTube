package com.yourtube.local

import android.content.Context
import com.yourtube.local.data.YourTubeRepository

object YourTube {

    @Volatile
    private var repository: YourTubeRepository? = null

    fun repo(context: Context): YourTubeRepository =
        repository ?: synchronized(this) {
            repository ?: YourTubeRepository(context.applicationContext).also { repository = it }
        }
}
