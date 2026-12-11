package ru.haykor.carmanager.feature.bundleEditor.component

import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.anAttachment
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.model.BundleField
import ru.haykor.carmanager.core.domain.model.BundleItemField
import ru.haykor.carmanager.core.domain.model.ServiceBundleFormInput
import ru.haykor.carmanager.core.domain.model.ServiceBundleItemFormInput
import ru.haykor.carmanager.feature.bundleEditor.component.BundleEditorState.Form
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BundleEditorReducerTest {

    private val carId = CarId("car")
    private val cat1 = aCategory(id = ServiceCategoryId("c1"), name = "Oil")
    private val cat2 = aCategory(id = ServiceCategoryId("c2"), name = "Filter")
    private val item1 = ServiceBundleItemFormInput(key = "k1", categoryId = cat1.id, price = "2500")
    private val input = ServiceBundleFormInput(
        carId = carId,
        title = "TO",
        date = 0L,
        atMileage = "50000",
        items = listOf(item1)
    )
    private val form: BundleEditorState = Form(
        input = input,
        initialInput = input,
        car = aCar(id = carId),
        categories = listOf(cat1, cat2)
    )

    @Test
    fun `adding and removing items updates list and calculates itemized total`() {
        val added = BundleEditorReducer.reduce(form, BundleEditorMutation.ItemAdded("k2")) as Form
        assertEquals(2, added.input.items.size)
        assertTrue(added.isDirty)

        val priced = BundleEditorReducer.reduce(
            added,
            BundleEditorMutation.ItemFieldChanged("k2", BundleItemField.PRICE, "1500")
        ) as Form
        assertEquals(4000L, priced.calculatedItemizedTotal)

        val removed = BundleEditorReducer.reduce(priced, BundleEditorMutation.ItemRemoved("k2")) as Form
        assertEquals(1, removed.input.items.size)
        assertEquals(2500L, removed.calculatedItemizedTotal)
    }

    @Test
    fun `switching pricing mode to itemized clears totalPrice and totalPrice error`() {
        val lumpSum = (form as Form).copy(
            input = input.copy(useLumpSumTotal = true, totalPrice = "9000")
        )
        val switched = BundleEditorReducer.reduce(lumpSum, BundleEditorMutation.PricingModeChanged(false)) as Form

        assertFalse(switched.input.useLumpSumTotal)
        assertEquals("", switched.input.totalPrice)
        assertNull(switched.errors[BundleField.TOTAL_PRICE])
    }

    @Test
    fun `adding and removing attachments updates sortOrder cleanly`() {
        val img = anAttachment(kind = AttachmentKind.IMAGE, relativePath = "attachments/1.jpg")
        val pdf = anAttachment(kind = AttachmentKind.PDF, relativePath = "attachments/2.pdf")

        val s1 = BundleEditorReducer.reduce(form, BundleEditorMutation.AttachmentAdded(img))
        val s2 = BundleEditorReducer.reduce(s1, BundleEditorMutation.AttachmentAdded(pdf)) as Form
        assertEquals(listOf(0, 1), s2.input.attachments.map { it.sortOrder })

        val s3 = BundleEditorReducer.reduce(s2, BundleEditorMutation.AttachmentRemoved(img.id)) as Form
        assertEquals(listOf(pdf.copy(sortOrder = 0)), s3.input.attachments)
    }

    @Test
    fun `loaded state starts clean`() {
        val loaded = BundleEditorReducer.reduce(
            BundleEditorState.Loading,
            BundleEditorMutation.InitialFormLoaded(
                input = input,
                car = aCar(id = carId),
                categories = listOf(cat1, cat2)
            )
        )
        assertIs<Form>(loaded)
        assertFalse(loaded.isDirty)
    }
}
