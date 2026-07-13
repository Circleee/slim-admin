import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { setupElementPlus } from './plugins/elementPlus'
import { setupElementIcons } from './plugins/icons'
import './theme/styles/index.scss'

import App from './App.vue'
import router from './router'
import { i18n } from './locales'
import { setupDirectives } from './directives'
import { setupGlobalMessage } from './utils/message'
import { setupVersionChecker } from './utils/versionCheck'

const app = createApp(App)

setupElementPlus(app)
setupElementIcons(app)

app.use(createPinia())
app.use(router)
app.use(i18n)
setupGlobalMessage(app)
setupDirectives(app)
setupVersionChecker()

app.mount('#app')
