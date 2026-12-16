import { Button, Center, Stack, Text, Title } from '@mantine/core';
import { Link } from 'react-router';

export function NotFoundPage() {
  return (
    <Center mih="100dvh" p="xl">
      <Stack gap="sm" align="center">
        <Title order={1} size="h2">
          Page not found
        </Title>
        <Text c="dimmed" size="sm">
          The page you are looking for does not exist.
        </Text>
        <Button component={Link} to="/tasks" variant="light">
          Back to Tasks
        </Button>
      </Stack>
    </Center>
  );
}
