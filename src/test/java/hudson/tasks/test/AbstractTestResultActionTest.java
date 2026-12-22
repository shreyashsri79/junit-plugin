package hudson.tasks.test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import org.junit.jupiter.api.Test;

class AbstractTestResultActionTest {

    @Test
    void findPreviousCorrespondingReturnsPreviousBuildsResult() {
        TrivialTestResult previous = new TrivialTestResult();
        TrivialTestResult current = new TrivialTestResult();
        TrivialTestResultAction action = spy(new TrivialTestResultAction(current));
        doReturn(new TrivialTestResultAction(previous)).when(action).getPreviousResult();

        assertSame(previous, action.findPreviousCorresponding(current));
    }
}
