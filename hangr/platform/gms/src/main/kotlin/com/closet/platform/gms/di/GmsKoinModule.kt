package com.closet.platform.gms.di

import com.closet.core.data.repository.BatchCaptioner
import com.closet.core.data.repository.CaptionEnrichmentProvider
import com.closet.features.chat.ChatDateParser
import com.closet.features.chat.ChatRouter
import com.closet.features.chat.LanguageDetector
import com.closet.features.chat.PatternChatRouter
import com.closet.features.chat.ai.OnDeviceChatProvider
import com.closet.features.wardrobe.repository.SubjectSegmenter
import com.closet.platform.gms.chat.MlKitChatDateParser
import com.closet.platform.gms.chat.MlKitLanguageDetector
import com.closet.platform.gms.chat.NanoChatProvider
import com.closet.platform.gms.wardrobe.MlKitImageCaptioner
import com.closet.platform.gms.wardrobe.MlKitSubjectSegmenter
import com.google.mlkit.genai.prompt.Generation
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module
import shared.nano.NanoInitializer
import shared.nano.mlkit.MlKitNanoInitializer

/**
 * GMS / ML Kit implementations of the feature capability interfaces. Included only by the
 * full flavor's `flavorModule` in `app`; foss includes the features' `*NoOpModule`s instead.
 */
val gmsModule = module {
    // chat
    single<OnDeviceChatProvider> { NanoChatProvider(get()) }
    single<ChatDateParser> { MlKitChatDateParser(get()) }
    single<LanguageDetector> { MlKitLanguageDetector() }
    single<ChatRouter> { PatternChatRouter(get(), get(), get(), get(), get(), get()) }

    // Nano's setup, for Settings: one client for all of it, made when it is first asked for.
    single<NanoInitializer> {
        val model by lazy { Generation.getClient() }
        MlKitNanoInitializer { model }
    }

    // wardrobe
    single<CaptionEnrichmentProvider> { MlKitImageCaptioner(androidContext(), get(), get()) } bind BatchCaptioner::class
    single<SubjectSegmenter> { MlKitSubjectSegmenter(androidContext()) }
}
