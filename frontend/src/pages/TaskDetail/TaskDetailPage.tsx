import { Stack, Text, Title } from '@mantine/core';
import { useParams } from 'react-router';

export function TaskDetailPage() {
  const { id } = useParams();

  return (
    <Stack gap="xs">
      <Title order={1} size="h2">
        Task #{id}
      </Title>
      <Text c="dimmed" size="sm">
        Task detail, edit, and delete will be built in Step 6.
      </Text>
    </Stack>
  );
}
