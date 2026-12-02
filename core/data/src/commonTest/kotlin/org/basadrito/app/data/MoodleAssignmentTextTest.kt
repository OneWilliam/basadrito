package org.basadrito.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import org.basadrito.app.data.moodle.dto.Assignment
import org.basadrito.app.data.moodle.dto.MoodleFile
import org.basadrito.app.data.moodle.dto.Submission
import org.basadrito.app.data.moodle.dto.SubmissionFileArea
import org.basadrito.app.data.moodle.dto.SubmissionPlugin
import org.basadrito.app.data.moodle.moodleIntroText

/** El enunciado y los archivos de una entrega llegan como HTML y plugins de Moodle. */
class MoodleAssignmentTextTest {
    @Test
    fun introKeepsParagraphsAndDropsMarkup() {
        val text =
            moodleIntroText(
                "<p>Lee el <b>capítulo</b> 1.</p><ul><li>Uno</li><li>Dos &amp; tres</li></ul>"
            )
        assertEquals("Lee el capítulo 1.\n• Uno\n• Dos & tres", text)
    }

    @Test
    fun blankIntroIsEmpty() {
        assertEquals("", moodleIntroText("   "))
    }

    @Test
    fun attachmentsMergeBothFieldsWithoutDuplicates() {
        val guide =
            MoodleFile(
                filename = "guia.pdf",
                fileSize = 10,
                fileUrl = "https://aula/1",
                mimeType = "application/pdf",
            )
        val rubric =
            MoodleFile(
                filename = "rubrica.pdf",
                fileSize = 20,
                fileUrl = "https://aula/2",
                mimeType = "application/pdf",
            )
        val assignment =
            Assignment(
                id = 5,
                course = 1,
                introAttachments = listOf(guide),
                introFiles = listOf(guide, rubric),
            )
        assertEquals(
            listOf("guia.pdf", "rubrica.pdf"),
            assignment.attachmentFiles.map { it.filename },
        )
    }

    @Test
    fun submissionFilesOnlyReadFilePlugins() {
        val file =
            MoodleFile(
                filename = "entrega.docx",
                fileSize = 3,
                fileUrl = "https://aula/3",
                mimeType =
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            )
        val submission =
            Submission(
                status = "draft",
                plugins =
                    listOf(
                        SubmissionPlugin(
                            type = "file",
                            fileAreas =
                                listOf(
                                    SubmissionFileArea(
                                        area = "submission_files",
                                        files = listOf(file),
                                    )
                                ),
                        ),
                        SubmissionPlugin(
                            type = "onlinetext",
                            fileAreas =
                                listOf(
                                    SubmissionFileArea(
                                        area = "submission_onlinetext",
                                        files = listOf(file),
                                    )
                                ),
                        ),
                    ),
            )
        assertEquals(listOf("entrega.docx"), submission.submissionFiles.map { it.filename })
        // La dirección publicada es la que permite abrir el archivo ya entregado.
        assertEquals("https://aula/3", submission.submissionFiles.single().fileUrl)
        assertEquals(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            submission.submissionFiles.single().mimeType,
        )
    }
}
