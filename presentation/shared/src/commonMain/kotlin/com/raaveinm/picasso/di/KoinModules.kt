package com.raaveinm.picasso.di

import com.raaveinm.picasso.AppConfig
import com.raaveinm.picasso.ui.app.ComposeKeyBindings
import com.raaveinm.picasso.ui.app.viewmodel.AppViewModel
import com.raaveinm.picasso.ui.canvas.viewmodel.CanvasViewModel
import com.raaveinm.picasso.ui.chat.viewmodel.ChatViewModel
import com.raaveinm.picasso.ui.settings.viewmodel.SettingsViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import org.koin.mp.KoinPlatformTools

private val presentationModule = module {
    single { ComposeKeyBindings(get()) }
    viewModelOf(::AppViewModel)
    viewModelOf(::CanvasViewModel)
    viewModelOf(::ChatViewModel)
    viewModelOf(::SettingsViewModel)
}

fun initKoin(config: KoinAppDeclaration? = null) {
    if (KoinPlatformTools.defaultContext().getOrNull() != null) return
    startKoin {
        config?.invoke(this)
        modules(applicationModule(AppConfig.STEAM_API_KEY, ComposeNotificationStrings), presentationModule)
    }
}
