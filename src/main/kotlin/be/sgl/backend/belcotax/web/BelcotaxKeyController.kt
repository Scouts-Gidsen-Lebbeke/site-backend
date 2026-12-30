package be.sgl.backend.belcotax.web

import be.sgl.backend.belcotax.application.BelcotaxSigningKey
import be.sgl.backend.shared.security.Public
import be.sgl.backend.shared.util.WhenNotBlank
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType.APPLICATION_JSON_VALUE
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/belcotax/oauth")
@WhenNotBlank("belcotax.api.private-key")
@Tag(name = "Belcotax", description = "Endpoints for creating Belcotax forms and dispatches.")
class BelcotaxKeyController(private val belcotaxSigningKey: BelcotaxSigningKey) {

    @GetMapping("/jwks", produces = [APPLICATION_JSON_VALUE])
    @Public
    @Operation(
        summary = "Retrieve the public key of this application.",
        description = "FPS Finance uses this key set to verify the requests that this application signs for the Belcotax API."
    )
    fun getPublicKeySet(): Map<String, Any> {
        return belcotaxSigningKey.publicKeySet()
    }
}
