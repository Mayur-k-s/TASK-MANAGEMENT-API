import { Stack, Text, Title } from '@mantine/core';

export function TaskFormPage() {
  return (
    <Stack gap="xs">
      <Title order={1} size="h2">
        New Task
      </Title>
      <Text c="dimmed" size="sm">
        Create and edit task form will be built in Step 5.
      </Text>
    </Stack>
  );
}
