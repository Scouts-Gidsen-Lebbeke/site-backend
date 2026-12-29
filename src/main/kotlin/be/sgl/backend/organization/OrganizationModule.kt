package be.sgl.backend.organization

import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

@PackageInfo
@ApplicationModule(allowedDependencies = ["shared", "people", "setting"])
class OrganizationModule
