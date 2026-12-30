package be.sgl.backend.belcotax

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

@PackageInfo
@ApplicationModule(allowedDependencies = ["shared", "activity", "organization", "people", "setting"])
class BelcotaxModule
