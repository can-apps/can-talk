package com.google.android.accessibility.utils

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XPostSummaryTest {
  private fun parts(summary: String) =
    XPostSummary.parseQuoting(summary)!!.run {
      listOf(reposted, name, badge, affiliation, handle, age, replyingTo, text, quoted, counts)
    }

  @Test fun aPostWithAQuoteIsSplit() {
    assertEquals(
      listOf("", "Leidy andrade", "", "", "@pame_colombia_", "HACE 42 MINUTOS", "", "Justo así",
        "Wasapraka 🍏. Ustedes no quieren a Cuba, ustedes odian. Fin", ""),
      parts("Leidy andrade. @pame_colombia_. Citar. Wasapraka 🍏. Ustedes no quieren a Cuba, " +
        "ustedes odian. Fin. Leidy andrade añadió. Justo así. HACE 42 MINUTOS"))
  }

  @Test fun repostsRepliesBadgesDatesAndCountsAreKept() {
    assertEquals(
      listOf("Repost de Eva", "M. Bleu", "Verificada", "", "@bleu", "08 nov",
        "En respuesta a @luis, @eva", "Mira. GOL. Video", "Luis. Hola", "1 respuesta. 3.664 reposts"),
      parts("Repost de Eva. M. Bleu. @bleu. Verificada. En respuesta a @luis, @eva. Citar. " +
        "Luis. Hola. M. Bleu añadió. Mira. GOL. Video. 08 nov. 1 respuesta. 3.664 reposts"))
  }

  @Test fun theCompanyOfAnAccountIsKept() {
    assertEquals(
      listOf("", "Javi", "Verificada", "Magnific", "@javi", "HACE 7 HORAS", "", "Mira",
        "Javi. Hola", "67 Me gusta"),
      parts("Javi. @javi. Verificada. Magnific. Citar. Javi. Hola. Javi añadió. Mira. " +
        "HACE 7 HORAS. 67 Me gusta"))
  }

  @Test fun theAgeOfAnEditedPostIsFound() {
    assertEquals(
      listOf("", "Dy", "", "", "@dy", "HACE 3 HORAS", "", "Nuevo. Imagen", "Dy. Hola",
        "Esta es la versión más reciente de este post. 6 respuestas. 36 Me gusta"),
      parts("Dy. @dy. Citar. Dy. Hola. Dy añadió. Nuevo. Imagen. HACE 3 HORAS. " +
        "Esta es la versión más reciente de este post. 6 respuestas. 36 Me gusta"))
  }

  @Test fun otherPostsAreLeftAsTheyAre() {
    assertNull(XPostSummary.parseQuoting("Ana. @ana. Hola. HACE 1 HORA"))
    assertNull(XPostSummary.parseQuoting("Ana. @ana. Vamos a. Citar. Eso. HACE 1 HORA"))
    assertNull(XPostSummary.parseQuoting("Ana. @ana. Citar. Luis. Hola. HACE 1 HORA"))
    assertNull(XPostSummary.parseQuoting("Notificaciones"))
  }

  @Test fun promotedPostsAreAds() {
    assertTrue(XPostSummary.isPromoted(
      "Venice. @VeniceAI. Tus secretos.. Promocionado. 08 nov. 225 respuestas. 8660 Me gusta"))
    assertTrue(XPostSummary.isPromoted("Ana. @ana. Hi. Promoted. Video. Nov 8. 2 likes"))
    assertFalse(XPostSummary.isPromoted("Ana. @ana. Un tuit Promocionado. HACE 1 HORA"))
    assertFalse(XPostSummary.isPromoted("Ana. @ana. Hola. Promocionados. HACE 1 HORA"))
    assertFalse(XPostSummary.isPromoted("Ana. @ana. Hola. Promocionado. " + "Texto ".repeat(40)))
    assertFalse(XPostSummary.isPromoted(null))
  }

  @Test fun agesAreWrittenAsInASentence() {
    val spanish = Locale.forLanguageTag("es")
    assertEquals("Hace 3 días", XPostSummary.sentenceCase("HACE 3 DÍAS", spanish))
    assertEquals("08 nov", XPostSummary.sentenceCase("08 nov", spanish))
  }
}
