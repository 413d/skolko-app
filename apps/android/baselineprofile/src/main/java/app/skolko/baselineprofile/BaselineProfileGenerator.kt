package app.skolko.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(
            packageName = "app.skolko",
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.text("SKOLKO")), 5_000)
        }
    }

    @Test
    fun generatePostStartupJourneys() {
        rule.collect(
            packageName = "app.skolko",
            includeInStartupProfile = false,
        ) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.text("SKOLKO")), 5_000)
            device.waitForIdle()

            // Exercise the currency picker sheet when rates are available.
            val addCurrency = device.findObject(By.text("Add currency"))
            if (addCurrency != null) {
                addCurrency.click()
                device.waitForIdle()
                device.pressBack()
            }
        }
    }
}
