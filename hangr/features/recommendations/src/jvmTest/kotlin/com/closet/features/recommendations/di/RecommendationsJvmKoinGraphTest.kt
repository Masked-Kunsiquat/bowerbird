package com.closet.features.recommendations.di

import androidx.lifecycle.SavedStateHandle
import com.closet.core.data.di.commonDataModule
import com.closet.core.data.di.jvmDataModule
import com.closet.core.ui.di.jvmUiModule
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import org.koin.dsl.module
import org.koin.test.verify.verify

class RecommendationsJvmKoinGraphTest {
    private val tmp = Files.createTempDirectory("recommendations-jvm").toFile()

    @AfterTest fun tearDown() {
        tmp.deleteRecursively()
    }

    @OptIn(org.koin.core.annotation.KoinExperimentalAPI::class)
    @Test
    fun verifies() {
        module {
            includes(
                jvmDataModule(tmp),
                commonDataModule,
                jvmUiModule(tmp),
                recommendationsModule,
            )
        }.verify(
            extraTypes = listOf(
                SavedStateHandle::class,
                HttpClientEngine::class,
                HttpClientConfig::class,
            ),
        )
    }
}
