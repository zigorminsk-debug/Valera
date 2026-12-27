package com.valera.skills

import com.valera.github.GitHubClient

/** Voice commands for reading and changing the Valera GitHub repository. */
class GitHubSkill : Skill {
    override val name = "GitHub"
    private val client = GitHubClient()

    private val createIssueStart = Regex(
        """^(?:создай|добавь)\s+(?:issue|задачу|задача)\b""",
        RegexOption.IGNORE_CASE
    )
    private val createIssue = Regex(
        """^(?:создай|добавь)\s+(?:issue|задачу|задача)(?:\s+с\s+заголовком)?\s+(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val closeIssueStart = Regex(
        """^(?:закрой|закрывай)\s+(?:issue|задачу|задача)\b""",
        RegexOption.IGNORE_CASE
    )
    private val closeIssue = Regex(
        """^(?:закрой|закрывай)\s+(?:issue|задачу|задача)\s*#?(\d+)\b""",
        RegexOption.IGNORE_CASE
    )
    private val createPr = Regex(
        """^(?:создай|открой)\s+(?:pr|pull request|пр)\s+из\s+(\S+)\s+в\s+(\S+)\s+с\s+заголовком\s+(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val listIssues = Regex(
        """^(?:покажи|список|открой)?\s*(?:issues|задачи|задач|открытые задачи)\b.*$""",
        RegexOption.IGNORE_CASE
    )
    private val listPullRequests = Regex(
        """^(?:покажи|список|открой)?\s*(?:prs|pull requests?|пр|пры)\b.*$""",
        RegexOption.IGNORE_CASE
    )
    private val listReleases = Regex(
        """^(?:покажи|список|открой)?\s*(?:releases?|релизы|релиз)\b.*$""",
        RegexOption.IGNORE_CASE
    )
    private val bodySeparator = Regex(
        """\s+(?:с\s+описанием|описание)\s*[:—-]?\s*""",
        RegexOption.IGNORE_CASE
    )

    override fun canHandle(text: String): Boolean {
        val command = text.trim()
        return createIssueStart.containsMatchIn(command) ||
            closeIssueStart.containsMatchIn(command) ||
            createPr.containsMatchIn(command) ||
            listIssues.containsMatchIn(command) ||
            listPullRequests.containsMatchIn(command) ||
            listReleases.containsMatchIn(command)
    }

    override suspend fun execute(text: String): String {
        val command = text.trim()
        return try {
            val close = closeIssue.find(command)
            val newPr = createPr.find(command)
            val newIssue = createIssue.find(command)
            when {
                close != null -> client.closeIssue(close.groupValues[1].toInt())
                newPr != null -> client.createPullRequest(
                    title = newPr.groupValues[3].trim(),
                    head = newPr.groupValues[1],
                    base = newPr.groupValues[2],
                    body = ""
                )
                createIssueStart.containsMatchIn(command) -> {
                    if (newIssue == null) {
                        "Укажите заголовок задачи, например: создай задачу проверить сборку"
                    } else {
                        val raw = newIssue.groupValues[1].trim()
                        val parts = bodySeparator.split(raw, limit = 2)
                        client.createIssue(
                            title = parts[0].trim(),
                            body = if (parts.size > 1) parts[1].trim() else ""
                        )
                    }
                }
                closeIssueStart.containsMatchIn(command) ->
                    "Укажите номер задачи, например: закрой issue 12"
                listIssues.containsMatchIn(command) -> client.listIssues()
                listPullRequests.containsMatchIn(command) -> client.listPullRequests()
                listReleases.containsMatchIn(command) -> client.listReleases()
                else -> "Не понял GitHub-команду."
            }
        } catch (e: Exception) {
            "GitHub: ${e.message}"
        }
    }
}
