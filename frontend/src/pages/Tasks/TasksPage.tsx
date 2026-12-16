import { Stack, Text, Title } from '@mantine/core';

export function TasksPage() {
  return (
    <Stack gap="xs">
      <Title order={1} size="h2">
        Tasks
      </Title>
      <Text c="dimmed" size="sm">
        Task list, URL filters, and Load more will be built in Step 4.
      </Text>
    </Stack>
  );
}
