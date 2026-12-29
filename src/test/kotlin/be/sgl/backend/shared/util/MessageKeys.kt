package be.sgl.backend.shared.util

import org.springframework.context.support.GenericApplicationContext
import org.springframework.context.support.StaticMessageSource

fun useMessageKeysAsMessages() {
    val messageSource = StaticMessageSource().apply { setUseCodeAsDefaultMessage(true) }
    val context = GenericApplicationContext()
    context.beanFactory.registerSingleton("messageSource", messageSource)
    context.refresh()
    I18nUtil().setApplicationContext(context)
}
