package pl.mkn.tdw.integrations.gitlab;

public interface GitLabSettingsPort {

    String getBaseUrl();

    String getGroup();

    boolean hasAuthentication();

    int getSearchResultsPerTerm();

    int getMaxCandidateCount();

    int getMaxMergeRequests();

    int getMaxMergeRequestCommits();

    int getMaxMergeRequestChangedFiles();
}
