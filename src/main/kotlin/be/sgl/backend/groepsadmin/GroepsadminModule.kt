package be.sgl.backend.groepsadmin

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

@PackageInfo
@ApplicationModule(allowedDependencies = ["shared", "people", "organization", "access", "membership"])
class GroepsadminModule
