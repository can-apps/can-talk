package com.google.android.accessibility.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class XAppProfileTest {
  private class Fake(
    override val text: String? = null,
    override val description: String? = null,
    override val isClickable: Boolean = false,
    override val isLongClickable: Boolean = false,
    override val isScreenReaderFocusable: Boolean = isClickable,
    override val isScrollable: Boolean = false,
    override val isImage: Boolean = false,
    override val isEditable: Boolean = false,
    override val hasCustomActions: Boolean = false,
    override val clickLabel: String? = null,
    override val isVisible: Boolean = true,
    override val packageName: String? = XAppProfile.PACKAGE,
    override val isNativeView: Boolean = false,
    override val left: Int = 0,
    override val top: Int = 0,
    override val right: Int = 100,
    override val children: List<Fake> = emptyList(),
  ) : XAppProfile.Node {
    override var parent: Fake? = null

    init {
      children.forEach { it.parent = this }
    }
  }

  private companion object {
    const val WIDTH = 1080
  }

  private fun rowButton(icon: String, count: String? = null, top: Int = 0) =
    Fake(isClickable = true, isLongClickable = true, top = top,
      children = listOfNotNull(Fake(description = icon), count?.let { Fake(text = it) }))

  private fun row(top: Int = 0) = listOf(rowButton("Responder", "87", top),
    rowButton("Repostear", "1.4K", top), rowButton("Me gusta", null, top),
    rowButton("Compartir", null, top))

  private fun post(vararg extra: Fake): Fake {
    return Fake(isClickable = true, hasCustomActions = true, right = WIDTH,
      children = listOf(Fake(description = "Ana. @ana. Hola. 87 respuestas", right = WIDTH),
        Fake(isClickable = true, isImage = true, description = "Ana"), Fake(text = "Ana")) +
        extra + row())
  }

  private fun list(vararg items: Fake) = Fake(isScrollable = true, right = WIDTH, children = items.toList())

  private val postActions = listOf("Responder", "Repostear", "Me gusta", "Compartir", "Ver perfil")

  @Test fun everythingInACardIsPartOfIt() {
    val card = post()
    Fake(isScrollable = true, children = listOf(list(card)))
    assertFalse(XAppProfile.isFolded(card))
    assertTrue(card.children.all(XAppProfile::isFolded))
  }

  @Test fun anItemOfAListInsideACardIsPartOfTheCard() {
    val image = Fake(isClickable = true, isImage = true, description = "Imagen")
    val card = post(list(image))
    list(card)
    assertTrue(XAppProfile.isFolded(image))
    assertSame(card, XAppProfile.cardAround(image))
  }

  @Test fun buttonsOutsideListsAndInOtherAppsStayStops() {
    val button = rowButton("Publicar")
    Fake(children = listOf(button))
    assertFalse(XAppProfile.isFolded(button))
    val other = Fake(isClickable = true, packageName = "another.app")
    list(Fake(isClickable = true, packageName = "another.app", children = listOf(other)))
    assertFalse(XAppProfile.isFolded(other))
  }

  @Test fun textFieldsInACardStayStops() {
    val field = Fake(isClickable = true, isEditable = true)
    list(post(field))
    assertFalse(XAppProfile.isFolded(field))
  }

  @Test fun aPostOffersOnlyTheButtonsMissingFromItsActions() {
    val card = post(Fake(isClickable = true, text = "Mostrar original"),
      Fake(isClickable = true, isImage = true, description = "Imagen", clickLabel = "Ver imagen"),
      Fake(isClickable = true, isImage = true, description = "Imagen", clickLabel = "Ver imagen"))
    list(card)
    assertEquals(listOf("Mostrar original", "Ver imagen 1", "Ver imagen 2"),
      XAppProfile.actionsOfCard(card, postActions, "Abrir la cita").map { it.label })
  }

  private fun person() =
    Fake(isClickable = true, right = WIDTH, children = listOf(Fake(description = "Ana"),
      Fake(text = "Ana"), Fake(text = "@ana"),
      Fake(isClickable = true, children = listOf(Fake(text = "Siguiendo")))))

  @Test fun aSuggestedPersonIsOneStop() {
    val card = person()
    list(Fake(isScrollable = true, children = listOf(Fake(children = listOf(card)))))
    assertTrue(XAppProfile.isCard(card))
    assertFalse(XAppProfile.isFolded(card))
    assertTrue(card.children.all(XAppProfile::isFolded))
  }

  @Test fun anItemBetweenShownOnesIsShown() {
    fun check(index: Int, vararg shown: Int) =
      XAppProfile.isBetweenShown(index, 5) { it in shown }
    assertTrue(check(2, 1, 3))
    assertTrue(check(2, 0, 4))
    assertFalse(check(2, 0, 1))
    assertFalse(check(2, 3, 4))
    assertFalse(check(-1, 3, 4))
  }

  @Test fun adsAreNotStops() {
    val ad = Fake(isClickable = true, right = WIDTH, children = listOf(Fake(right = WIDTH,
      description = "Ana. @ana. Compra ya.. Promocionado. Video. 08 nov. 2 reposts")))
    val next = post()
    list(post(), ad, next)
    assertTrue(XAppProfile.isFolded(ad))
    assertFalse(XAppProfile.isFolded(next))
  }

  @Test fun theAuthorOfAQuotedPostIsFound() {
    val card = post(Fake(children = listOf(Fake(isClickable = true, children = listOf(
      Fake(description = "Citar"), Fake(text = "Luis"), Fake(description = "Verificada"),
      Fake(text = "@luis"), Fake(text = "· 17h"), Fake(text = "Hola"))))))
    val quoted = XAppProfile.quotedPostOf(card)!!
    assertEquals(listOf("Luis", "Verificada", "@luis", "17h"),
      listOf(quoted.name, quoted.badge, quoted.handle, quoted.age))
    assertNull(XAppProfile.quotedPostOf(post()))
    assertEquals(listOf("Abrir la cita"),
      XAppProfile.actionsOfCard(card, postActions, "Abrir la cita").map { it.label })
    assertTrue(XAppProfile.isTextOfQuote(card, "Hola"))
    assertFalse(XAppProfile.isTextOfQuote(card, "#hola"))
  }

  @Test fun anAdIsReadWithItsMenuWhenTouched() {
    val card = Fake(isClickable = true, right = WIDTH, children = listOf(
      Fake(isClickable = true, isImage = true, description = "Icono"),
      Fake(isClickable = true, text = "Compra ya"),
      Fake(isClickable = true),
      Fake(isClickable = true, isImage = true, description = "Silenciar")))
    val menu = Fake(isClickable = true, isImage = true, description = "Opciones del anuncio")
    val empty = Fake(isClickable = true, right = WIDTH)
    val next = post()
    list(post(), Fake(isNativeView = true, children = listOf(card)), menu, empty, next)
    assertTrue((card.children + card + menu + empty).all(XAppProfile::isFolded))
    assertFalse(XAppProfile.isFolded(next))
    assertEquals(listOf("Compra ya"), XAppProfile.readableNodes(card).map { it.text })
    assertEquals(listOf("Icono", "Silenciar", "Opciones del anuncio"),
      XAppProfile.actionsOfCard(card, emptyList(), "Abrir la cita").map { it.label })
  }

  @Test fun picturesInAGridStayStops() {
    val pictures = List(3) { Fake(isClickable = true, isImage = true) }
    val views = List(3) { Fake(isClickable = true) }
    list(*(pictures + views).toTypedArray())
    assertFalse((pictures + views).any(XAppProfile::isFolded))
  }

  @Test fun aPersonIsReadOnceWithTheFollowButton() {
    val card = person()
    list(card)
    assertNull(XAppProfile.summaryOf(card))
    assertEquals(listOf("Ana", "@ana", "Siguiendo"),
      XAppProfile.readableNodes(card).map { it.description ?: it.text })
    assertEquals(listOf("Siguiendo"), XAppProfile.actionsOfCard(card, emptyList(), "Abrir la cita").map { it.label })
  }

  @Test fun aNotificationSkipsThePicturesOfItsPeople() {
    val card = Fake(isClickable = true, right = WIDTH, children = listOf(
      Fake(description = "Imagen de perfil de Ana",
        children = listOf(Fake(isClickable = true, isImage = true, description = "Ana"))),
      Fake(text = "Ana te siguió")))
    list(card)
    assertEquals(listOf("Ana te siguió"), XAppProfile.readableNodes(card).map { it.text })
  }

  @Test fun aTrendDoesNotReadItsMenuButton() {
    val card = Fake(isClickable = true, children = listOf(Fake(text = "Betis"),
      Fake(isClickable = true, children = listOf(Fake(description = "Más opciones")))))
    list(card)
    assertEquals(listOf("Betis"), XAppProfile.readableNodes(card).map { it.text })
    assertEquals(listOf("Más opciones"),
      XAppProfile.actionsOfCard(card, emptyList(), "Abrir la cita").map { it.label })
  }

  private val author = Fake(isClickable = true, children = listOf(
    Fake(isClickable = true, isImage = true, description = "Ana"), Fake(text = "Ana")))

  @Test fun theOpenedPostIsOneStop() {
    val text = Fake(text = "Hola", isScreenReaderFocusable = true)
    val date = Fake(text = "19 ago", isScreenReaderFocusable = true)
    val follow = Fake(isClickable = true, text = "Seguir")
    val sort = Fake(isClickable = true, text = "Relevantes")
    val replied = post()
    val buttons = row(top = 850)
    list(replied, author, follow, text, date, *buttons.toTypedArray(), sort, post())
    assertFalse(XAppProfile.isFolded(text))
    assertTrue((listOf(author, follow, date) + buttons).all(XAppProfile::isFolded))
    assertTrue(XAppProfile.isFolded(author.children[1]))
    assertFalse(XAppProfile.isFolded(sort))
    assertFalse(XAppProfile.isFolded(replied))
    val opened = XAppProfile.openedPostOf(date)!!
    assertSame(text, opened.anchor)
    assertEquals("1.4K", XAppProfile.countOf(opened.buttons[1]))
    assertNull(XAppProfile.countOf(opened.buttons[2]))
    assertEquals(
      listOf("Responder", "Repostear", "Me gusta", "Compartir", "Ver perfil", "Seguir"),
      XAppProfile.actionsOfOpenedPost(opened, "Ver perfil").map { it.label })
  }

  @Test fun theOpenedPostIsOneStopWithItsButtonsPartlyHidden() {
    val text = Fake(text = "Hola", isScreenReaderFocusable = true)
    val buttons = listOf(rowButton("Responder", top = 2020)) + row(top = 2083)
    list(text, *buttons.toTypedArray())
    assertFalse(XAppProfile.isFolded(text))
    assertTrue(buttons.all(XAppProfile::isFolded))
  }

  @Test fun aLongOpenedPostIsOneStopBeforeItsButtonsScrollIn() {
    val author = Fake(isClickable = true, right = 765,
      children = listOf(Fake(isClickable = true, isImage = true), Fake(text = "Ana")))
    val follow = Fake(isClickable = true, text = "Seguir", left = 788, right = 956)
    val menu = Fake(isClickable = true, description = "Opciones del post", left = 956, right = WIDTH)
    val text = Fake(text = "Hola", isScreenReaderFocusable = true)
    val image = Fake(isClickable = true, isLongClickable = true, isImage = true, description = "Mar")
    val replied = post()
    list(replied, author, follow, menu, text, image)
    assertTrue(listOf(author, follow, menu, image).all(XAppProfile::isFolded))
    assertFalse(XAppProfile.isFolded(text))
    assertFalse(XAppProfile.isFolded(replied))
  }

  @Test fun theOpenedPostReadsItsMediaButNotItsIcons() {
    val menu = Fake(isClickable = true, description = "Opciones del post")
    val video = Fake(isClickable = true, isLongClickable = true,
      children = listOf(Fake(description = "Video")))
    val items = listOf(menu, Fake(text = "Hola", isScreenReaderFocusable = true), video)
    list(*(items + row(top = 850)).toTypedArray())
    assertEquals(listOf("Hola", "Video"),
      items.flatMap(XAppProfile::readableNodes).map { it.text ?: it.description })
  }

  @Test fun theButtonsOfTheOpenedPostAreStopsOnceItsTextIsOffScreen() {
    val buttons = row()
    list(Fake(text = "Hola", isScreenReaderFocusable = true, isVisible = false),
      *buttons.toTypedArray())
    assertFalse(buttons.any(XAppProfile::isFolded))
  }
}
