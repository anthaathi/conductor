import { Box, Grid, Typography } from "@mui/material";
import { MagnifyingGlass as SearchIcon } from "@phosphor-icons/react";
import { Button, Paper } from "components";
import SectionHeader from "components/layout/SectionHeader";
import Header from "components/ui/Header";
import ConductorInput from "components/ui/inputs/ConductorInput";
import ConductorSelect from "components/ui/inputs/ConductorSelect";
import SectionContainer from "components/ui/layout/SectionContainer";
import { searchHumanTasks } from "commonServices/humanTasks";
import { useCallback, useEffect, useState } from "react";
import { Helmet } from "react-helmet";
import {
  AssigneeType,
  HumanExecutionTask,
  HumanTaskAssignee,
  HumanTaskState,
  SearchType,
} from "types/HumanTaskTypes";
import { useAuthHeaders } from "utils/query";
import { HumanTaskTable } from "./HumanTaskTable";

export const MyTasksPage = () => {
  const authHeaders = useAuthHeaders();
  const [userId, setUserId] = useState("");
  const [userType, setUserType] = useState(AssigneeType.CONDUCTOR_USER);
  const [groups, setGroups] = useState("");
  const [tasks, setTasks] = useState<HumanExecutionTask[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const search = useCallback(async () => {
    const groupType =
      userType === AssigneeType.EXTERNAL_USER
        ? AssigneeType.EXTERNAL_GROUP
        : AssigneeType.CONDUCTOR_GROUP;
    const userActor: HumanTaskAssignee | undefined = userId.trim()
      ? { userType, user: userId.trim() }
      : undefined;
    const groupActors: HumanTaskAssignee[] = groups
      .split(",")
      .map((group) => group.trim())
      .filter(Boolean)
      .map((group) => ({ userType: groupType, user: group }));
    setLoading(true);
    setError("");
    try {
      const result = await searchHumanTasks(
        {
          searchType: SearchType.MY_TASKS,
          start: 0,
          size: 50,
          assignees: [...(userActor ? [userActor] : []), ...groupActors],
          claimants: userActor ? [userActor] : [],
          states: [
            HumanTaskState.PENDING,
            HumanTaskState.ASSIGNED,
            HumanTaskState.IN_PROGRESS,
          ],
        },
        authHeaders,
      );
      setTasks(result.results || result.hits || []);
    } catch {
      setError("Unable to search User Tasks");
    } finally {
      setLoading(false);
    }
  }, [authHeaders, groups, userId, userType]);

  useEffect(() => {
    void search();
  }, [search]);

  return (
    <>
      <Helmet>
        <title>My Tasks</title>
      </Helmet>
      <SectionHeader title="My Tasks" _deprecate_marginTop={0} />
      <SectionContainer>
        <Paper variant="outlined">
          <Box padding={6}>
            <Grid container spacing={3} sx={{ width: "100%" }} pt={2}>
              <Grid size={{ xs: 12, md: 3 }}>
                <ConductorSelect
                  id="actor-type"
                  fullWidth
                  label="Actor type"
                  value={userType}
                  items={[
                    {
                      label: "Conductor user",
                      value: AssigneeType.CONDUCTOR_USER,
                    },
                    {
                      label: "External user",
                      value: AssigneeType.EXTERNAL_USER,
                    },
                  ]}
                  onChange={(event) =>
                    setUserType(event.target.value as AssigneeType)
                  }
                />
              </Grid>
              <Grid size={{ xs: 12, md: 3 }}>
                <ConductorInput
                  id="my-user-id"
                  fullWidth
                  label="My user id"
                  value={userId}
                  onTextInputChange={setUserId}
                  placeholder="alice@example.com"
                  showClearButton
                />
              </Grid>
              <Grid size={{ xs: 12, md: 6 }}>
                <ConductorInput
                  id="my-groups"
                  fullWidth
                  label="My groups"
                  value={groups}
                  onTextInputChange={setGroups}
                  helperText="Comma-separated group ids"
                  placeholder="loan-reviewers, regional-approvers"
                  showClearButton
                />
              </Grid>
              <Grid
                display="flex"
                justifyContent="end"
                alignItems="center"
                size={{ xs: 12 }}
              >
                <Button
                  id="search-my-tasks-btn"
                  type="button"
                  onClick={search}
                  startIcon={<SearchIcon />}
                  disabled={loading}
                >
                  Search
                </Button>
              </Grid>
            </Grid>
          </Box>
          <Header loading={loading} />
          {error ? (
            <Typography color="error" sx={{ p: 3 }}>
              {error}
            </Typography>
          ) : (
            <HumanTaskTable tasks={tasks} localStorageKey="myHumanTasksTable" />
          )}
        </Paper>
      </SectionContainer>
    </>
  );
};
