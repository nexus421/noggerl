package bayern.kickner.noggerl.web

import io.ktor.http.HttpStatusCode
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals

class HealthTest {
    @OptIn(ExperimentalPathApi::class)
    @Test
    fun `health follows the data directory`() = testNoggerl {
        assertEquals(HttpStatusCode.OK, get("/healthz", user = null).status)
        Path.of(services.config.dataDir).deleteRecursively()
        assertEquals(HttpStatusCode.ServiceUnavailable, get("/healthz", user = null).status)
    }
}
