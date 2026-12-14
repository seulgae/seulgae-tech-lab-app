package com.seulgae.techlab.app

import android.content.Context
import java.time.Clock

/**
 * 수동 의존성 컨테이너. 저장소·스토어를 프로퍼티로 더해 간다.
 * 시각은 항상 [clock]에서 구한다(테스트에서 고정 가능).
 *
 * @author 길태형
 * @version 1.0, 앱 뼈대
 */
class AppContainer(
    val context: Context,
    val clock: Clock = Clock.systemDefaultZone(),
)
