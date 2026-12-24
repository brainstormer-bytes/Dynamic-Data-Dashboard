package com.axlero.dashboard.Criteria_API.dataset.service;

import com.axlero.dashboard.Criteria_API.dataset.entity.SalesRecord;
import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.SingularAttribute;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * The allowlist for dataset columns, read from the JPA metamodel of SalesRecord at startup: every basic attribute
 * except the id and the dataset association, with the DataType its Java type implies (String -> STRING,
 * BigDecimal / Integer -> NUMBER, LocalDate -> DATE). Today: amount, product, quantity, region, saleDate.
 * Adding an attribute to the entity extends the allowlist; nothing a client sends ever does.
 */
@Component
public class SalesRecordColumns {

    private final Map<String, DataType> allowlist;
    private final Map<String, Class<?>> javaTypes;

    public SalesRecordColumns(EntityManagerFactory entityManagerFactory) {
        EntityType<SalesRecord> type = entityManagerFactory.getMetamodel().entity(SalesRecord.class);
        Map<String, DataType> columns = new TreeMap<>();
        Map<String, Class<?>> types = new TreeMap<>();
        for (SingularAttribute<? super SalesRecord, ?> attribute : type.getSingularAttributes()) {
            if (attribute.isId() || attribute.isAssociation()) {
                continue;
            }
            DataType dataType = dataTypeOf(attribute.getJavaType());
            if (dataType != null) {
                columns.put(attribute.getName(), dataType);
                types.put(attribute.getName(), attribute.getJavaType());
            }
        }
        this.allowlist = Collections.unmodifiableMap(columns);
        this.javaTypes = Collections.unmodifiableMap(types);
    }

    /** attribute name -> data type, sorted by name, read-only. */
    public Map<String, DataType> allowlist() {
        return allowlist;
    }

    /**
     * The allowlist's own string that equals {@code name}, or null. The query engine only ever hands attribute names to the
     * Criteria API after they passed through here, so a request string is never used as a path.
     */
    public String canonicalName(String name) {
        if (name == null) {
            return null;
        }
        for (String allowed : allowlist.keySet()) {
            if (allowed.equals(name)) {
                return allowed;
            }
        }
        return null;
    }

    /** The Java type of the entity attribute behind a column (BigDecimal, Integer, String, LocalDate...). */
    public Class<?> javaTypeOf(String canonicalName) {
        return javaTypes.get(canonicalName);
    }

    private static DataType dataTypeOf(Class<?> javaType) {
        if (javaType == String.class) {
            return DataType.STRING;
        }
        if (javaType == BigDecimal.class || javaType == Integer.class || javaType == Long.class
                || javaType == Short.class || javaType == Double.class || javaType == Float.class) {
            return DataType.NUMBER;
        }
        if (javaType == LocalDate.class || javaType == LocalDateTime.class) {
            return DataType.DATE;
        }
        return null;
    }
}
