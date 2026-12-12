package com.example.fitnessclub.testsupport;

import org.mockito.stubbing.Answer;
import lombok.experimental.UtilityClass;

@UtilityClass
public class MockitoSaveHelper {
    public static <T> Answer<T> returnsArgument() {
        return invocation -> invocation.getArgument(0);
    }
}
