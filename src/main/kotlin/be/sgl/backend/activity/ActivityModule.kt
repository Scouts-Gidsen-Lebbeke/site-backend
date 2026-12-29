package be.sgl.backend.activity

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

@PackageInfo
@ApplicationModule(allowedDependencies = ["shared", "people", "organization", "membership", "payment"])
class ActivityModule
