package com.seulgae.techlab.app

import org.junit.Assert.assertNotNull
import org.junit.Test

/** 서버 주소 통로(local.properties → BuildConfig)가 있는지 확인한다. */
class BuildConfigTest {
    @Test
    fun serverUrlIsString() {
        assertNotNull(BuildConfig.SERVER_URL)
    }
}
