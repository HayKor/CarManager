package ru.haykor.carmanager.core.domain.policy

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.domain.model.AttachmentKind

interface AttachmentPolicy {
    val maxCount: Int?
    val allowedKinds: Set<AttachmentKind>

    fun canAdd(currentCount: Int, kind: AttachmentKind): Boolean =
        kind in allowedKinds && (maxCount == null || currentCount < maxCount!!)
}

@Inject
@ContributesBinding(AppScope::class)
class UnlimitedAttachmentPolicy : AttachmentPolicy {
    override val maxCount: Int? = null
    override val allowedKinds: Set<AttachmentKind> = setOf(AttachmentKind.IMAGE, AttachmentKind.PDF)
}
