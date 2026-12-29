package be.sgl.backend.setting.domain.repository

import be.sgl.backend.setting.domain.entity.Setting
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface SettingRepository : JpaRepository<Setting, String>