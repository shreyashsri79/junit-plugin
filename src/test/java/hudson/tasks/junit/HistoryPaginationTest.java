package hudson.tasks.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import hudson.model.FreeStyleBuild;
import hudson.model.FreeStyleProject;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.SingleFileSCM;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class HistoryPaginationTest {

    @Test
    void fileStorageIncludesLastBuildOnPage(JenkinsRule rule) throws Exception {
        FreeStyleProject project = rule.createFreeStyleProject();
        String report = "<testsuite><testcase classname='Example' name='passed'/></testsuite>";
        project.setScm(new SingleFileSCM("report.xml", report));
        project.getPublishersList().add(new JUnitResultArchiver("report.xml"));
        rule.buildAndAssertSuccess(project);
        FreeStyleBuild build = rule.buildAndAssertSuccess(project);
        History history = build.getAction(TestResultAction.class).getResult().getHistory();

        History.HistoryTableResult page = history.retrieveHistorySummary(0, 1);
        assertEquals(2, page.getHistorySummaries().size());
        assertEquals(2, page.parseResult.buildsRequested);

        History.HistoryTableResult singleBuild = history.retrieveHistorySummary(0, 0);
        assertEquals(1, singleBuild.getHistorySummaries().size());
        assertEquals(1, singleBuild.parseResult.buildsRequested);
    }
}
