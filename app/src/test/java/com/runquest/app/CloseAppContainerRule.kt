package com.runquest.app

import androidx.test.core.app.ApplicationProvider
import org.junit.rules.ExternalResource

/**
 * 테스트가 끝나면 앱 컨테이너(백그라운드 작업·DB)를 닫는다.
 * 테스트마다 새 앱이 만들어지므로, 닫지 않으면 이전 테스트의 작업이 공용 작업 스레드를 붙잡아
 * 다음 테스트의 DB 읽기가 멈출 수 있다.
 *
 * compose 규칙보다 **바깥**(`@get:Rule(order = 0)`, compose 는 `order = 1`)에 둬야 한다.
 * 화면(액티비티·ViewModel)이 닫히기 전에 DB 를 닫으면, 아직 DB 를 읽던 ViewModel 이 오류를 내고
 * 그 오류가 다음 테스트로 넘어가 엉뚱한 테스트가 실패한다(UncaughtExceptionsBeforeTest).
 */
class CloseAppContainerRule : ExternalResource() {
    override fun after() {
        ApplicationProvider.getApplicationContext<RunQuestApplication>().container.close()
    }
}
