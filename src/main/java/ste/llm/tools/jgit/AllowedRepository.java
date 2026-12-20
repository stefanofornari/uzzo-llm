/*
 * Copyright 2026 the original author or authors from the Uzzo LLM project
 * (https://github.com/stefanofornari/uzzo-llm).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ste.llm.tools.jgit;

import java.net.URISyntaxException;
import org.eclipse.jgit.transport.URIish;

/**
 * The only repository URL remote operations may talk to. URLs match on HTTPS
 * scheme, host, port and path; a trailing {@code /} or {@code .git} is ignored.
 */
class AllowedRepository {

    private final URIish allowed;

    AllowedRepository(final String url) {
        try {
            allowed = new URIish(url);
        } catch (URISyntaxException x) {
            throw new IllegalArgumentException("invalid repository URL", x);
        }
        if (!isHttps(allowed)) {
            throw new IllegalArgumentException("the allowed repository URL must be an https URL");
        }
    }

    boolean matches(final URIish url) {
        return isHttps(url)
            && allowed.getHost().equalsIgnoreCase(url.getHost())
            && port(allowed) == port(url)
            && path(allowed).equals(path(url));
    }

    private boolean isHttps(final URIish url) {
        return "https".equalsIgnoreCase(url.getScheme()) && url.getHost() != null;
    }

    private int port(final URIish url) {
        return (url.getPort() < 0) ? 443 : url.getPort();
    }

    private String path(final URIish url) {
        return String.valueOf(url.getRawPath())
            .replaceFirst("/+$", "")
            .replaceFirst("\\.git$", "");
    }
}
