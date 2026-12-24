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
package ste.llm.tools.indexer;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.BDDAssertions.then;
import static ste.llm.tools.DeclaredResourcesTest.declared;
import static ste.llm.tools.ResourceType.JVM;
import static ste.llm.tools.ResourceType.PROPERTIES;
import static ste.llm.tools.ResourceType.VARIABLES;

/**
 * Checks the resources declared by IndexerTools (see notes.md of US-000031).
 */
public class IndexerToolsResourcesTest {

    @Test
    public void declares_the_properties_read_by_lucene_and_javaparser() {
        then(declared(IndexerTools.class, PROPERTIES)).containsExactlyInAnyOrder(
            "java.vendor", "java.vm.info", "java.vm.name", "java.vm.vendor",
            "os.arch", "os.name", "os.version", "sun.arch.data.model",
            "lucene.cms.override_core_count", "lucene.useScalarFMA", "lucene.useVectorFMA",
            "org.apache.lucene.codecs.lucene90.compressing.Lucene90CompressingStoredFieldsWriter.enableBulkMerge",
            "org.apache.lucene.store.defaultReadAdvice",
            "org.apache.lucene.vectorization.upperJavaFeatureVersion",
            "tests.seed", "tests.forceintegervectors", "tests.vectorsize",
            "line.separator"
        );
    }

    @Test
    public void declares_no_variable_and_no_jvm_operation() {
        then(declared(IndexerTools.class, VARIABLES)).isEmpty();
        then(declared(IndexerTools.class, JVM)).isEmpty();
    }
}
