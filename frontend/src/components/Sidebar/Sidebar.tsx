import {
  ActionIcon,
  Avatar,
  Box,
  Divider,
  Group,
  NavLink,
  Text,
  TextInput,
} from '@mantine/core';
import { NavLink as RouterNavLink, useLocation, useNavigate } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';
import { useAuthStore } from '../../store';
import {
  BoardIcon,
  DashboardIcon,
  LogoutIcon,
  PeopleIcon,
  SearchIcon,
  TasksIcon,
  WaveLogoIcon,
} from './SidebarIcons';
import classes from './Sidebar.module.css';

interface SidebarProps {
  onNavigate?: () => void;
}

const NAV_ITEMS = [
  { to: '/dashboard', label: 'Dashboard', Icon: DashboardIcon },
  { to: '/board', label: 'Board', Icon: BoardIcon },
  { to: '/tasks', label: 'Tasks', Icon: TasksIcon },
  { to: '/people', label: 'People', Icon: PeopleIcon },
] as const;

export function Sidebar({ onNavigate }: SidebarProps) {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const clearToken = useAuthStore((state) => state.clearToken);

  const handleLogout = () => {
    clearToken();
    queryClient.clear();
    onNavigate?.();
    navigate('/login', { replace: true });
  };

  return (
    <Box className={classes.sidebar}>
      <Group gap="xs" className={classes.brandRow}>
        <Box className={classes.logoMark}>
          <WaveLogoIcon />
        </Box>
        <Text className={classes.brandName}>TaskTide</Text>
      </Group>

      <Box className={classes.searchWrap}>
        <TextInput
          disabled
          placeholder="Search"
          aria-label="Search (disabled)"
          leftSection={<SearchIcon />}
          rightSection={<span className={classes.shortcutKey}>⌘K</span>}
          rightSectionWidth={46}
          classNames={{ input: classes.searchInput }}
        />
      </Box>

      <nav aria-label="Main navigation" className={classes.navList}>
        {NAV_ITEMS.map(({ to, label, Icon }) => {
          const isActive =
            to === '/tasks'
              ? pathname === '/tasks' || pathname.startsWith('/tasks/')
              : pathname === to;

          return (
            <NavLink
              key={to}
              component={RouterNavLink}
              to={to}
              label={label}
              leftSection={<Icon />}
              active={isActive}
              onClick={onNavigate}
              classNames={{
                root: classes.navLink,
                label: classes.navLabel,
                section: classes.navSection,
              }}
            />
          );
        })}
      </nav>

      <Box className={classes.footer}>
        <Divider color="#E9EAEB" />
        <Group gap="sm" wrap="nowrap" className={classes.accountRow}>
          <Avatar
            size={40}
            radius="xl"
            classNames={{ root: classes.avatar, placeholder: classes.avatar }}
          >
            YT
          </Avatar>
          <Box className={classes.accountMeta}>
            <Text className={classes.accountTitle} truncate="end">
              GoREST token
            </Text>
            <Text className={classes.accountSubtitle} truncate="end">
              Signed in
            </Text>
          </Box>
          <ActionIcon
            variant="subtle"
            color="gray"
            size="lg"
            aria-label="Log out"
            onClick={handleLogout}
          >
            <LogoutIcon />
          </ActionIcon>
        </Group>
      </Box>
    </Box>
  );
}
