package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SurveyDatabase
import com.example.data.local.SurveyFeatureEntity
import com.example.data.local.SurveyProjectEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches Ban do Khao sat and main tabs render`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Bản đồ Khảo sát", context.getString(R.string.app_name))

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_map").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_features").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_projects").assertIsDisplayed()
    }

    @Test
    fun `open sample data displays missing asset guidance when sample geojson is not bundled`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_projects").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_sample_data_button").assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("Chưa có dữ liệu mẫu"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Chưa có dữ liệu mẫu").assertIsDisplayed()
        composeRule.onNodeWithText("app/src/main/assets/du_lieu_mau_gis_tphcm.geojson").assertIsDisplayed()
    }

    @Test
    fun `open CSCN workflow from map renders 4 step tabs`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_cscn_from_map_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cscn_tab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("cscn_tab_1").assertIsDisplayed()
        composeRule.onNodeWithTag("cscn_tab_2").assertIsDisplayed()
        composeRule.onNodeWithTag("cscn_tab_3").assertIsDisplayed()
    }

    @Test
    fun `room persistence survives database reopen`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "test_reopen_survey.db"
            context.deleteDatabase(dbName)

            val db1 = Room.databaseBuilder(context, SurveyDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            val now = System.currentTimeMillis()
            db1.surveyDao().saveProjectBundle(
                project = SurveyProjectEntity("p_reopen", "Dự án kiểm thử", "", false, null, null, now, now),
                layers = emptyList(),
                features = listOf(
                    SurveyFeatureEntity(
                        rowId = "p_reopen::f1",
                        featureId = "f1",
                        projectId = "p_reopen",
                        layerId = "lop_mac_dinh",
                        featureCode = "F1",
                        name = "Điểm lưu trữ",
                        roleKey = "",
                        category = null,
                        geometryType = "Point",
                        geometryJson = """{"type":"Point","coordinates":[106.7,10.77]}""",
                        propertiesJson = "{}",
                        boundaryConfirmed = true,
                        verificationSource = null,
                        verificationDate = null,
                        recordCode = null,
                        ownerId = null,
                        ownerStatus = null,
                        notes = null,
                        statusLabel = "Đã lưu",
                        createdAt = now,
                        updatedAt = now
                    )
                ),
                profile = null
            )
            db1.close()

            val db2 = Room.databaseBuilder(context, SurveyDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            val loadedProject = db2.surveyDao().getProjectById("p_reopen")
            val loadedFeatures = db2.surveyDao().getFeaturesSync("p_reopen")
            assertNotNull(loadedProject)
            assertEquals("Dự án kiểm thử", loadedProject!!.name)
            assertEquals(1, loadedFeatures.size)
            assertEquals("Điểm lưu trữ", loadedFeatures.first().name)
            db2.close()
            context.deleteDatabase(dbName)
        }
    }
}
