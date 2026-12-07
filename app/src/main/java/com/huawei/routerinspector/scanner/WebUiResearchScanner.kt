        networkLog.add(
            NetworkLogEntry(
                url = resp.url,
                method = "GET",
                requestTimeMillis = System.currentTimeMillis(),
                safeHeaders = resp.headers.associate { it.name to it.value },
                requestParamsRedacted = "",
                httpStatus = resp.statusCode,
                apiErrorCode = resp.apiError?.code,
                responseSnippetRedacted = body.take(512),
                latencyMs = resp.latencyMs,
                error = if (resp.reachable) null else (resp.errorMessage ?: resp.errorType)
            )
        )