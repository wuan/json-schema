package com.mercateo.jsonschema;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import java.util.Map;

public class RegressionFixtures {

    @CycleB
    @Retention(RetentionPolicy.RUNTIME)
    public @interface CycleA {
    }

    @CycleA
    @Retention(RetentionPolicy.RUNTIME)
    public @interface CycleB {
    }

    public static class CyclicAnnotationHolder {
        @CycleA
        public String value;
    }

    public static class RawListHolder {
        @SuppressWarnings("rawtypes")
        public List list;
    }

    public static class MapFieldHolder {
        public Map<String, String> map;
    }

    public static class MapGetterHolder {
        private Map<String, Integer> map;

        public Map<String, Integer> getMap() {
            return map;
        }
    }

    public static class PrivateMethodHolder {
        private String secret;

        public String getPublic() {
            return "public";
        }

        private String secret() {
            return secret;
        }
    }

    public static class GetNamedHolder {
        public String get() {
            return "x";
        }
    }

    public static class FieldAndGetterHolder {
        public String foo;

        public String getFoo() {
            return foo;
        }
    }

    public static class MapReferenceHolder {
        public SchemaGeneratorClasses.Element element;

        public Map<String, SchemaGeneratorClasses.Element> map;
    }
}
