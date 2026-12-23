package com.truelabelai.truelabel_ai.repository;

import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.enums.InputType;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductSpecsTest {

    @Mock
    private Root<Product> root;

    @Mock
    private CriteriaQuery<?> query;

    @Mock
    private CriteriaBuilder cb;

    @Mock
    private Predicate predicate;

    @Mock
    private Path<Object> path;

    @Mock
    private Expression<String> lowerExpression;

    @Test
    @DisplayName("hasNameContaining with null or blank string returns conjunction")
    void hasNameContaining_blankOrNull_returnsConjunction() {
        when(cb.conjunction()).thenReturn(predicate);

        Predicate p1 = ProductSpecs.hasNameContaining(null).toPredicate(root, query, cb);
        Predicate p2 = ProductSpecs.hasNameContaining("   ").toPredicate(root, query, cb);

        assertThat(p1).isSameAs(predicate);
        assertThat(p2).isSameAs(predicate);
        verify(cb, times(2)).conjunction();
    }

    @Test
    @DisplayName("hasNameContaining with valid name builds like predicate with lowercased term and escape char")
    @SuppressWarnings("unchecked")
    void hasNameContaining_validName_buildsLikePredicate() {
        when(root.get("productName")).thenReturn((Path) path);
        when(cb.lower(any(Expression.class))).thenReturn(lowerExpression);
        when(cb.like(lowerExpression, "%oat%", '\\')).thenReturn(predicate);

        Predicate result = ProductSpecs.hasNameContaining("  Oat  ").toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
        verify(cb).like(lowerExpression, "%oat%", '\\');
    }

    @Test
    @DisplayName("escapeLike properly escapes %, _, and backslashes")
    void escapeLike_escapesWildcards() {
        assertThat(ProductSpecs.escapeLike("100%")).isEqualTo("100\\%");
        assertThat(ProductSpecs.escapeLike("a_b")).isEqualTo("a\\_b");
        assertThat(ProductSpecs.escapeLike("c\\d")).isEqualTo("c\\\\d");
        assertThat(ProductSpecs.escapeLike(null)).isEmpty();
    }

    @Test
    @DisplayName("hasInputType with null returns conjunction")
    void hasInputType_null_returnsConjunction() {
        when(cb.conjunction()).thenReturn(predicate);

        Predicate result = ProductSpecs.hasInputType(null).toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
        verify(cb).conjunction();
    }

    @Test
    @DisplayName("hasInputType with InputType returns equal predicate")
    @SuppressWarnings("unchecked")
    void hasInputType_valid_returnsEqualPredicate() {
        when(root.get("inputType")).thenReturn((Path) path);
        when(cb.equal(path, InputType.BARCODE)).thenReturn(predicate);

        Predicate result = ProductSpecs.hasInputType(InputType.BARCODE).toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
        verify(cb).equal(path, InputType.BARCODE);
    }

    @Test
    @DisplayName("filterBy with nulls returns base specification")
    void filterBy_nulls_returnsSpecification() {
        when(cb.conjunction()).thenReturn(predicate);

        Specification<Product> spec = ProductSpecs.filterBy(null, null);
        Predicate result = spec.toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
    }

    @Test
    @DisplayName("filterBy with name and inputType combines predicates")
    @SuppressWarnings("unchecked")
    void filterBy_nameAndInputType_combinesPredicates() {
        Predicate namePredicate = mock(Predicate.class);
        Predicate typePredicate = mock(Predicate.class);
        Predicate combinedPredicate = mock(Predicate.class);

        when(cb.conjunction()).thenReturn(predicate);
        when(root.get("productName")).thenReturn((Path) path);
        when(cb.lower(any(Expression.class))).thenReturn(lowerExpression);
        when(cb.like(lowerExpression, "%almond%", '\\')).thenReturn(namePredicate);

        when(root.get("inputType")).thenReturn((Path) path);
        when(cb.equal(path, InputType.IMAGE)).thenReturn(typePredicate);

        when(cb.and(any(), any())).thenReturn(combinedPredicate);

        Specification<Product> spec = ProductSpecs.filterBy("Almond", InputType.IMAGE);
        Predicate result = spec.toPredicate(root, query, cb);

        assertThat(result).isNotNull();
    }
}
