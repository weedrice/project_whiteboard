import { createRouter, createWebHistory } from 'vue-router'
import { createAppNavigationGuard } from '@/router/guards'
import { installChunkLoadRecovery } from '@/router/chunkLoadRecovery'
import { createRoutes } from '@/router/routes'
import { scrollBehavior } from '@/router/scrollBehavior'
import ErrorPage from '@/views/common/ErrorPage.vue'

const router = createRouter({
    history: createWebHistory(import.meta.env.BASE_URL),
    scrollBehavior,
    // Keep recovery in the initial bundle without making the route table import auth and API code.
    routes: createRoutes(ErrorPage),
})

router.beforeEach(createAppNavigationGuard())
installChunkLoadRecovery(router)

export default router
