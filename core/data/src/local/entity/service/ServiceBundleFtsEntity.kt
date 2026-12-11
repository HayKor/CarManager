package ru.haykor.carmanager.core.data.local.entity.service

import androidx.room3.Entity
import androidx.room3.Fts5

@Fts5(contentEntity = ServiceBundleEntity::class)
@Entity(tableName = "bundles_fts")
data class ServiceBundleFtsEntity(val title: String?, val note: String?)
