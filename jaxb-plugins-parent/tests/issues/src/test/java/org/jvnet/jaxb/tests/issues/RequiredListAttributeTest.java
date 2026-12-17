package org.jvnet.jaxb.tests.issues;

import java.util.Arrays;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class RequiredListAttributeTest {

    @Test
    public void equalsComparesTheListOfTheOtherObject() {
        final IssueRequiredListAttributeType unset = new IssueRequiredListAttributeType();
        final IssueRequiredListAttributeType set = new IssueRequiredListAttributeType();
        set.getCodes().add("a");

        Assertions.assertNotEquals(unset, set);
        Assertions.assertNotEquals(set, unset);
    }

    @Test
    public void equalsDoesNotChangeTheOtherObject() {
        final IssueRequiredListAttributeType unset = new IssueRequiredListAttributeType();
        final IssueRequiredListAttributeType set = new IssueRequiredListAttributeType();
        set.getCodes().add("a");

        Assertions.assertFalse(set.equals(unset));
        Assertions.assertNull(unset.codes);
    }

    @Test
    public void unsetListDoesNotEqualEmptyList() {
        // Since #576 an empty required list is set (it marshals as codes=""), so it differs from an unset one,
        // as hashCode already treats it.
        final IssueRequiredListAttributeType unset = new IssueRequiredListAttributeType();
        final IssueRequiredListAttributeType empty = new IssueRequiredListAttributeType();
        empty.getCodes();

        Assertions.assertNotEquals(unset, empty);
        Assertions.assertNotEquals(empty, unset);
    }

    @Test
    public void mergeFromReadsTheListsOfLeftAndRight() {
        final IssueRequiredListAttributeType left = new IssueRequiredListAttributeType();
        final IssueRequiredListAttributeType right = new IssueRequiredListAttributeType();
        right.getCodes().add("a");
        final IssueRequiredListAttributeType merged = new IssueRequiredListAttributeType();

        merged.mergeFrom(left, right);

        Assertions.assertEquals(Arrays.asList("a"), merged.codes);
    }
}
