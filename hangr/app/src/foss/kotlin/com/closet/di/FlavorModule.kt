package com.closet.di

import com.closet.features.chat.di.chatNoOpModule
import com.closet.features.wardrobe.di.wardrobeNoOpModule
import org.koin.dsl.module
import shared.nano.NanoInitializer
import shared.nano.UnavailableNanoInitializer

/** foss flavor: the features' pure-Kotlin no-op capability bindings; no GMS. */
val flavorModule = module {
    includes(chatNoOpModule, wardrobeNoOpModule)
    single<NanoInitializer> { UnavailableNanoInitializer }
}
