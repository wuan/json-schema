package com.mercateo.jsonschema

import com.mercateo.jsonschema.mapper.PropertyChecker
import com.mercateo.jsonschema.property.collector.FieldCollector
import com.mercateo.jsonschema.property.collector.FieldCollectorConfig
import com.mercateo.jsonschema.property.collector.MethodCollector
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RegressionTest {

    class A {
        @JvmField
        var b: B? = null
    }

    class B {
        @JvmField
        var a: A? = null

        @JvmField
        var x: String? = null
    }

    class LongHolder {
        @JvmField
        var value: Long = 0L
    }

    class UuidHolder {
        @JvmField
        var id: UUID? = null
    }

    class BigDecimalHolder {
        @JvmField
        var amount: BigDecimal? = null
    }

    class WildcardHolder {
        @JvmField
        var list: List<out Number>? = null
    }

    class ShortByteCharHolder {
        @JvmField
        var shortValue: Short = 0

        @JvmField
        var byteValue: Byte = 0

        @JvmField
        var charValue: Char = 'a'
    }

    private fun fieldGenerator() =
        SchemaGenerator(propertyCollectors = listOf(FieldCollector(FieldCollectorConfig(true))))

    private fun methodGenerator() =
        SchemaGenerator(propertyCollectors = listOf(MethodCollector()))

    @Test
    fun schemaGenerationIsIndependentOfCallOrder() {
        val generator = fieldGenerator()
        generator.generateSchema(A::class.java)
        val afterA = generator.generateSchema(B::class.java)

        val fresh = fieldGenerator().generateSchema(B::class.java)

        assertThat(afterA.toString()).isEqualTo(fresh.toString())
        assertThat(afterA.toString()).contains("\"x\"")
    }

    @Test
    fun repeatedGenerationReturnsEqualSchemas() {
        val generator = fieldGenerator()
        val first = generator.generateSchema(SchemaGeneratorClasses.References::class.java)
        val second = generator.generateSchema(SchemaGeneratorClasses.References::class.java)

        assertThat(first.toString()).isEqualTo(second.toString())
    }

    @Test
    fun propertyCheckerResultsAreCachedPerChecker() {
        val generator = fieldGenerator()
        val unfiltered = generator.generateSchema(SchemaGeneratorClasses.Simple::class.java)
        val filtered = generator.generateSchema(
            SchemaGeneratorClasses.Simple::class.java,
            propertyChecker = PropertyChecker.fromPredicate { it.name != "foo" })
        val unfilteredAgain = generator.generateSchema(SchemaGeneratorClasses.Simple::class.java)

        assertThat(unfiltered.toString()).contains("\"foo\"")
        assertThat(filtered.toString()).doesNotContain("\"foo\"")
        assertThat(unfilteredAgain.toString()).isEqualTo(unfiltered.toString())
    }

    @Test
    fun longDefaultValueIsNotTruncated() {
        val holder = LongHolder()
        holder.value = 9999999999L

        val schema = fieldGenerator().generateSchema(LongHolder::class.java, holder)

        assertThat(schema.toString()).contains("\"default\":9999999999")
    }

    @Test
    fun uuidDefaultValueDoesNotCrash() {
        val holder = UuidHolder()
        holder.id = UUID.randomUUID()

        val schema = fieldGenerator().generateSchema(UuidHolder::class.java, holder)

        assertThat(schema.toString()).contains("\"default\":\"${holder.id}\"")
    }

    @Test
    fun bigDecimalDefaultValueDoesNotCrash() {
        val holder = BigDecimalHolder()
        holder.amount = BigDecimal.TEN

        val schema = fieldGenerator().generateSchema(BigDecimalHolder::class.java, holder)

        assertThat(schema.toString()).contains("\"default\":10")
    }

    @Test
    fun mapFieldGeneratesAdditionalProperties() {
        val schema = fieldGenerator().generateSchema(RegressionFixtures.MapFieldHolder::class.java)

        assertThat(schema.toString())
            .isEqualTo("{\"type\":\"object\",\"properties\":{\"map\":{\"type\":\"object\",\"additionalProperties\":{\"type\":\"string\"}}}}")
    }

    @Test
    fun mapGetterGeneratesAdditionalProperties() {
        val schema = methodGenerator().generateSchema(RegressionFixtures.MapGetterHolder::class.java)

        assertThat(schema.toString())
            .isEqualTo("{\"type\":\"object\",\"properties\":{\"map\":{\"type\":\"object\",\"additionalProperties\":{\"type\":\"integer\"}}}}")
    }

    @Test
    fun rawListFieldGeneratesArraySchema() {
        val schema = fieldGenerator().generateSchema(RegressionFixtures.RawListHolder::class.java)

        assertThat(schema.toString()).contains("\"list\":{\"type\":\"array\"")
    }

    @Test
    fun cyclicMetaAnnotationsDoNotHang() {
        val schema = fieldGenerator().generateSchema(RegressionFixtures.CyclicAnnotationHolder::class.java)

        assertThat(schema.toString()).contains("\"value\":{\"type\":\"string\"}")
    }

    @Test
    fun polymorphicTypeWithDefaultValueDoesNotCrash() {
        val holder = Polymorphism()
        holder.contact = EmailContact().apply { emailAddress = "a@b.c" }
        holder.name = "name"

        val schema = fieldGenerator().generateSchema(Polymorphism::class.java, holder)

        assertThat(schema.toString()).contains("\"emailAddress\"")
        assertThat(schema.toString()).contains("\"default\":\"a@b.c\"")
    }

    @Test
    fun privateMethodsAreNotCollected() {
        val generator = methodGenerator()
        val schema = generator.generateSchema(RegressionFixtures.PrivateMethodHolder::class.java)

        assertThat(schema.toString()).doesNotContain("secret")
        assertThat(schema.toString()).contains("\"public\"")

        // value access must not fail either
        val withDefault = generator.generateSchema(
            RegressionFixtures.PrivateMethodHolder::class.java,
            RegressionFixtures.PrivateMethodHolder()
        )
        assertThat(withDefault.toString()).contains("\"default\":\"public\"")
    }

    @Test
    fun methodNamedGetDoesNotCrash() {
        val schema = methodGenerator().generateSchema(RegressionFixtures.GetNamedHolder::class.java)

        assertThat(schema.toString()).contains("\"get\":{\"type\":\"string\"}")
    }

    @Test
    fun wildcardTypeIsResolvedToUpperBound() {
        val schema = fieldGenerator().generateSchema(WildcardHolder::class.java)

        assertThat(schema.toString()).contains("\"list\":{\"type\":\"array\",\"items\":{\"type\":\"number\"}")
    }

    @Test
    fun duplicatePropertyNamesAreDeduplicated() {
        val generator = SchemaGenerator(
            propertyCollectors = listOf(
                FieldCollector(FieldCollectorConfig(true)),
                MethodCollector()
            )
        )

        val schema = generator.generateSchema(RegressionFixtures.FieldAndGetterHolder::class.java)

        assertThat(schema.toString())
            .isEqualTo("{\"type\":\"object\",\"properties\":{\"foo\":{\"type\":\"string\"}}}")
    }

    @Test
    fun mapValueTypeIsReferencedWhenUsedElsewhere() {
        val schema = fieldGenerator().generateSchema(RegressionFixtures.MapReferenceHolder::class.java)

        assertThat(schema.toString())
            .isEqualTo("{\"type\":\"object\",\"properties\":{\"element\":{\"type\":\"object\",\"properties\":{\"id\":{\"type\":\"string\"},\"name\":{\"type\":\"string\"}},\"id\":\"#/element\"},\"map\":{\"type\":\"object\",\"additionalProperties\":{\"\$ref\":\"#/element\"}}}}")
    }

    @Test
    fun shortByteAndCharFieldsAreMapped() {
        val schema = fieldGenerator().generateSchema(ShortByteCharHolder::class.java)

        assertThat(schema.toString()).contains("\"shortValue\":{\"type\":\"integer\"}")
        assertThat(schema.toString()).contains("\"byteValue\":{\"type\":\"integer\"}")
        assertThat(schema.toString()).contains("\"charValue\":{\"type\":\"string\"}")
    }

    @Test
    fun concurrentGenerationOnSharedGeneratorIsConsistent() {
        val generator = fieldGenerator()
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val results = ConcurrentLinkedQueue<String>()
        val errors = ConcurrentLinkedQueue<Throwable>()

        val tasks = (1..100).map {
            pool.submit {
                start.await()
                try {
                    results.add(generator.generateSchema(SchemaGeneratorClasses.Benchmark::class.java).toString())
                } catch (e: Throwable) {
                    errors.add(e)
                }
            }
        }
        start.countDown()
        tasks.forEach { it.get(60, TimeUnit.SECONDS) }
        pool.shutdown()

        assertThat(errors).isEmpty()
        assertThat(results.distinct().size).isEqualTo(1)
    }
}
