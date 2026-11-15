package mocks

import forms.snapshots.SnapshotFormData
import models.SnapshotCreationResult
import org.mockito.Mockito.*
import org.scalatestplus.mockito.MockitoSugar
import services.SnapshotService

trait MockSnapshotService extends MockitoSugar:
  val mockSnapshotService = mock[SnapshotService]

  def mockCreateSnapshot(userId: Long, data: SnapshotFormData)(
    result: SnapshotCreationResult,
  ): Unit =
    when(mockSnapshotService.create(userId, data)).thenReturn(result)
