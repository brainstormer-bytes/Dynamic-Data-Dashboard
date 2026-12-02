package com.axlero.dashboard.Criteria_API.service;

import com.axlero.dashboard.Criteria_API.entity.SalesRecord;
import com.axlero.dashboard.Criteria_API.enums.DataType;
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

    public SalesRecordColumns(EntityManagerFactory entityManagerFactory) {
        EntityType<SalesRecord> type = entityManagerFactory.getMetamodel().entity(SalesRecord.class);
        Map<String, DataType> columns = new TreeMap<>();
        for (SingularAttribute<? super SalesRecord, ?> attribute : type.getSingularAttributes()) {
            if (attribute.isId() || attribute.isAssociation()) {
                continue;
            }
            DataType dataType = dataTypeOf(attribute.getJavaType());
            if (dataType != null) {
                columns.put(attribute.getName(), dataType);
            }
        }
        this.allowlist = Collections.unmodifiableMap(columns);
    }

    /** attribute name -> data type, sorted by name, read-only. */
    public Map<String, DataType> allowlist() {
        return allowlist;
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
